// A tiny SMTP server that keeps emails in memory, so tests can read them and nothing real is sent.
import { createServer } from 'node:net'

export async function openMailbox(port) {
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

  return {
    messages,
    close: () => server.close(),

    /** Waits for the next email to this address, removes it and returns the path of its reset link. */
    async resetLink(address) {
      for (let i = 0; i < 80; i++) {
        const index = messages.findIndex((message) => message.to === address)
        if (index >= 0) {
          const [{ text }] = messages.splice(index, 1)
          const link = new URL(text.match(/https?:\/\/\S+\/reset-password\?token=[\w-]+/)[0])
          return { origin: link.origin, path: link.pathname + link.search }
        }
        await new Promise((resolve) => setTimeout(resolve, 100))
      }
      throw new Error(`No email arrived for ${address}`)
    },
  }
}
