// Small helpers around puppeteer-core. Every action waits for its target first.
import { existsSync, mkdirSync, readdirSync } from 'node:fs'
import { homedir } from 'node:os'
import { join } from 'node:path'
import puppeteer from 'puppeteer-core'
import { openMailbox } from './mailbox.mjs'

const URL_BASE = process.env.E2E_URL
const TIMEOUT = 8000
export const PASSWORD = 'password123'
/** Of the account that run.sh lets the backend create at its first start. */
const TPO_PASSWORD = 'password12345'

function findChrome() {
  if (process.env.CHROME_PATH) return process.env.CHROME_PATH
  const cache = join(homedir(), '.cache/ms-playwright')
  const shells = existsSync(cache) ? readdirSync(cache).filter((name) => name.startsWith('chromium_headless_shell')) : []
  const found = shells
    .sort()
    .reverse()
    .map((name) => join(cache, name, 'chrome-headless-shell-linux64/chrome-headless-shell'))
    .find(existsSync)
  if (found) return found
  throw new Error('No browser found. Set CHROME_PATH to a recent Chrome or Chromium.')
}

export async function launch() {
  const browser = await puppeteer.launch({
    executablePath: findChrome(),
    headless: 'shell',
    args: ['--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage'],
  })
  const problems = []
  return { problems, close: async () => {
      ;(await openMailbox()).close()
      await browser.close()
    }, newUser: () => newUser(browser, problems) }
}

/** Opens a separate browser session, so several users can be signed in at once. */
async function newUser(browser, problems) {
  const page = await (await browser.createBrowserContext()).newPage()
  await page.setViewport({ width: 1280, height: 850 })
  page.setDefaultTimeout(TIMEOUT)
  // Tests look at the files the website made. Its security policy does not let them load one by its address.
  await page.evaluateOnNewDocument(() => {
    const create = URL.createObjectURL
    window.createdFiles = {}
    URL.createObjectURL = (file) => {
      const url = create.call(URL, file)
      window.createdFiles[url] = file
      return url
    }
  })
  page.on('pageerror', (error) => problems.push(error.message))
  page.on('console', (message) => {
    // Expected 4xx responses are logged by the browser too, so ignore those.
    if (message.type() === 'error' && !message.text().includes('Failed to load resource')) problems.push(message.text())
  })

  const waitFor = (check, what, ...args) =>
    page.waitForFunction(check, {}, ...args).catch(async () => {
      const text = await page.evaluate(() => document.body.innerText)
      throw new Error(`Timed out waiting for ${what} at ${page.url()}\n--- page text ---\n${text.slice(0, 1500)}`)
    })

  const user = {
    page,
    open: (path) => page.goto(URL_BASE + path),
    sees: (text) => waitFor((t) => document.body.innerText.includes(t), `"${text}"`, text),
    doesNotSee: (text) => waitFor((t) => !document.body.innerText.includes(t), `"${text}" to disappear`, text),
    isAt: (path) => waitFor((p) => location.pathname === p, `address ${path}`, path),

    /** Clicks a button or link by its text or accessible name. Prefers an open dialog. */
    async click(name) {
      const find = (n) => {
        const scope = document.querySelector('dialog[open]') ?? document
        return [...scope.querySelectorAll('button, a')].find(
          (el) => !el.disabled && el.checkVisibility() && (el.ariaLabel === n || el.innerText.trim() === n),
        )
      }
      const handle = await waitFor(find, `button "${name}"`, name)
      await handle.evaluate((el) => el.click())
    },

    async fill(values) {
      for (const [name, value] of Object.entries(values)) {
        const input = await page.waitForSelector(`:is(form, dialog) [name="${name}"]`, { visible: true })
        const isPicker = await input.evaluate((el) => el.type.startsWith('date') || el.type === 'time')
        if (await input.evaluate((el) => el.tagName === 'SELECT')) {
          // The options can still be loading.
          await waitFor((el, v) => [...el.options].some((o) => o.value === v), `option ${value} in ${name}`, input, value)
          await input.select(value)
          continue
        }
        if (isPicker) {
          await input.evaluate((el, v) => {
            Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(el, v)
            el.dispatchEvent(new Event('input', { bubbles: true }))
          }, value)
          continue
        }
        await input.click({ count: 3 })
        await page.keyboard.press('Backspace')
        if (value) await input.type(value)
      }
    },

    /** Ticks or unticks options of a checkbox group by their values. */
    async toggle(name, ...values) {
      for (const value of values) {
        const box = await page.waitForSelector(`form input[type=checkbox][name="${name}"][value="${value}"]`)
        await box.click()
      }
    },

    /** Chooses an option in a form select by its visible text. */
    async choose(name, text) {
      // Wrapped in an object, because the empty option's value ("") would look like "not found".
      const find = (n, t) => {
        const options = [...(document.querySelector(`form select[name="${n}"]`)?.options ?? [])]
        const option = options.find((o) => o.text === t)
        return option && { value: option.value }
      }
      const { value } = await (await waitFor(find, `option "${text}" in ${name}`, name, text)).jsonValue()
      await page.select(`form select[name="${name}"]`, value)
    },

    /** The TPO opens a slot. Without times it uses the full-day preset, 9:00 am to 5:00 pm. */
    async createSlot(date, startAt, endAt) {
      await user.open('/tpo/slots/new')
      await user.fill({ date })
      if (startAt) await user.fill({ startAt, endAt })
      else await user.click('Full day')
      await user.submit()
      await user.sees('Slot created')
    },

    async submit() {
      const button = await page.waitForSelector('main button[type=submit]:not(:disabled)')
      await button.evaluate((el) => el.click())
    },

    async search(text) {
      const input = await page.waitForSelector('input[type=search]')
      await input.click({ count: 3 })
      await page.keyboard.press('Backspace')
      if (text) await input.type(text)
    },

    async filter(label, value) {
      const selector = `select[aria-label="${label}"]`
      await page.waitForSelector(selector)
      await page.select(selector, value)
    },

    /** Sets a date filter by its label. An empty value clears it. */
    async filterDate(label, value) {
      const input = await page.waitForSelector(`input[type=date][aria-label="${label}"]`)
      await input.evaluate((el, v) => {
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(el, v)
        el.dispatchEvent(new Event('input', { bubbles: true }))
      }, value)
    },

    async register(name, email) {
      await user.open('/register')
      const mailbox = await openMailbox()
      await user.fill({ name, email })
      await user.submit()
      await user.sees('Check your email')
      await user.open((await mailbox.registrationLink(email)).path)
      await user.fill({ password: PASSWORD, confirmPassword: PASSWORD })
      await user.submit()
      await user.isAt('/login')
    },

    async login(email, password = email === 'tpo@example.com' ? TPO_PASSWORD : PASSWORD) {
      await user.open('/login')
      await user.fill({ email, password })
      await user.submit()
    },

    async logOut() {
      await (await page.waitForSelector('header button[aria-expanded]:has(.rounded-full.size-9)')).click()
      await user.click('Log out')
    },

    hasButton: (name) =>
      page.evaluate((n) => [...document.querySelectorAll('button')].some((el) => el.innerText.trim() === n), name),

    /** True when the page scrolls sideways, which breaks phone layouts. */
    async overflowsOnMobile(path) {
      await page.setViewport({ width: 375, height: 740 })
      await user.open(path)
      await page.waitForSelector('main h1')
      await user.doesNotSee('Loading')
      const overflows = await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)
      await user.screenshot(`mobile${path.replaceAll('/', '-')}`)
      await page.setViewport({ width: 1280, height: 850 })
      return overflows
    },

    async screenshot(name) {
      const folder = process.env.E2E_SCREENSHOTS
      if (!folder) return
      mkdirSync(folder, { recursive: true })
      await page.screenshot({ path: join(folder, `${name}.png`) })
    },
  }
  return user
}
