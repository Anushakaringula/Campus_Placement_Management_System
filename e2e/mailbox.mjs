// A tiny SMTP server that keeps emails in memory, so tests can read them and nothing real is sent.
import { createServer } from 'node:net'

let current

/** One mailbox for the whole test file, because only one server can listen on the port. */
export function openMailbox(port = Number(process.env.E2E_SMTP_PORT)) {
  current ??= startMailbox(port)
  return current
}

async function startMailbox(port) {
  const messages = []

  const server = createServer((socket) => {
    let buffer = ''
    let to = ''
    let readingMessage = false
    socket.setEncoding('utf8')
    socket.on('error', () => {})
    socket.write('220 test\r\n')

    socket.on('data', (chunk) => {
      buffer += chunk
      for (;;) {
        const end = readingMessage ? '\r\n.\r\n' : '\r\n'
        const at = buffer.indexOf(end)
        if (at < 0) return
        const text = buffer.slice(0, at)
        buffer = buffer.slice(at + end.length)

        if (readingMessage) {
          messages.push({ to, text })
          readingMessage = false
          socket.write('250 stored\r\n')
          continue
        }
        const command = text.slice(0, 4).toUpperCase()
        if (command === 'RCPT') to = text.match(/<(.+)>/)[1]
        readingMessage = command === 'DATA'
        if (command === 'QUIT') socket.end('221 bye\r\n')
        else socket.write(readingMessage ? '354 go on\r\n' : '250 ok\r\n')
      }
    })
  })
  await new Promise((resolve) => server.listen(port, '127.0.0.1', resolve))

  /** Waits for the next email to this address that matches, and removes it. */
  const next = async (address, pattern = /(?:)/) => {
    for (let i = 0; i < 80; i++) {
      const index = messages.findIndex(({ to, text }) => to === address && pattern.test(text))
      if (index >= 0) return messages.splice(index, 1)[0]
      await new Promise((resolve) => setTimeout(resolve, 100))
    }
    throw new Error(`No email arrived for ${address}`)
  }

  const linkFor = async (address, page) => {
    const { text } = await next(address, new RegExp(`/${page}\\?token=`))
    const link = new URL(text.match(new RegExp(`https?://\\S+/${page}\\?token=[\\w-]+`))[0])
    return { origin: link.origin, path: link.pathname + link.search }
  }

  return {
    messages,
    next,
    close() {
      current = undefined
      server.close()
    },

    /** Waits for the next email to this address, removes it and returns the path of its link. */
    resetLink: (address) => linkFor(address, 'reset-password'),
    registrationLink: (address) => linkFor(address, 'confirm-registration'),
  }
}
