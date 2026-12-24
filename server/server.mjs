import http from 'node:http'
import https from 'node:https'
import { createHash, createHmac, randomBytes, randomInt } from 'node:crypto'
import { existsSync, mkdirSync, chmodSync } from 'node:fs'
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { DatabaseSync } from 'node:sqlite'

const PORT = Number(process.env.PORT || 8787)
const DEV_MODE = process.env.DEV_MODE === '1'
const HOST = process.env.HOST || '127.0.0.1'
const OTP_SECRET = process.env.OTP_SECRET || 'mogmo-local-dev-secret'
const DB_PATH = resolve(process.env.DB_PATH || './data/mogmo.db')
const SESSION_DAYS = Number(process.env.SESSION_DAYS || 30)
const MAX_BODY = 25 * 1024 * 1024

if (!DEV_MODE && (!process.env.OTP_SECRET || !process.env.RESEND_API_KEY || !process.env.RESEND_FROM)) {
  throw new Error('Production requires OTP_SECRET, RESEND_API_KEY and RESEND_FROM')
}

mkdirSync(dirname(DB_PATH), { recursive: true, mode: 0o700 })
try { chmodSync(dirname(DB_PATH), 0o700); chmodSync(DB_PATH, 0o600) } catch {}
const db = new DatabaseSync(DB_PATH)
db.exec(`
  PRAGMA journal_mode = WAL;
  PRAGMA foreign_keys = ON;
  CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    email TEXT NOT NULL UNIQUE,
    created_at INTEGER NOT NULL
  );
  CREATE TABLE IF NOT EXISTS login_codes (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    email TEXT NOT NULL,
    code_hash TEXT NOT NULL,
    expires_at INTEGER NOT NULL,
    consumed_at INTEGER,
    attempts INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE
  );
  CREATE TABLE IF NOT EXISTS sessions (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    token_hash TEXT NOT NULL UNIQUE,
    created_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL,
    revoked_at INTEGER,
    FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE
  );
  CREATE TABLE IF NOT EXISTS snapshots (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL,
    revision INTEGER NOT NULL,
    payload TEXT NOT NULL,
    checksum TEXT NOT NULL,
    device_id TEXT,
    created_at INTEGER NOT NULL,
    UNIQUE(user_id, revision),
    FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE
  );
  CREATE INDEX IF NOT EXISTS idx_snapshots_user_rev ON snapshots(user_id, revision DESC);
  CREATE INDEX IF NOT EXISTS idx_codes_email ON login_codes(email, created_at DESC);
  CREATE INDEX IF NOT EXISTS idx_sessions_hash ON sessions(token_hash);
`)

const now = () => Date.now()
const uid = () => randomBytes(16).toString('hex')
const hash = (value) => createHash('sha256').update(value).digest('hex')
const codeHash = (email, code) => createHmac('sha256', OTP_SECRET).update(`${email}:${code}`).digest('hex')
const normalizeEmail = (value) => String(value || '').trim().toLowerCase()
const validEmail = (value) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value) && value.length <= 254

function json(res, status, body) {
  const data = JSON.stringify(body)
  res.writeHead(status, {
    'content-type': 'application/json; charset=utf-8',
    'content-length': Buffer.byteLength(data),
    'cache-control': 'no-store',
    'x-content-type-options': 'nosniff',
    'referrer-policy': 'no-referrer'
  })
  res.end(data)
}

function readBody(req) {
  return new Promise((resolvePromise, reject) => {
    let size = 0
    let tooLarge = false
    const chunks = []
    req.on('data', (chunk) => {
      if (tooLarge) return
      size += chunk.length
      if (size > MAX_BODY) {
        tooLarge = true
        reject(new Error('payload_too_large'))
        req.resume()
        return
      }
      chunks.push(chunk)
    })
    req.on('end', () => {
      if (tooLarge) return
      try {
        const text = Buffer.concat(chunks).toString('utf8')
        resolvePromise(text ? JSON.parse(text) : {})
      } catch {
        reject(new Error('invalid_json'))
      }
    })
    req.on('error', reject)
  })
}

function bearer(req) {
  const header = req.headers.authorization || ''
  return header.startsWith('Bearer ') ? header.slice(7).trim() : ''
}

function auth(req) {
  const token = bearer(req)
  if (!token) return null
  const row = db.prepare(`
    SELECT s.id AS session_id, s.expires_at, u.id AS user_id, u.email
    FROM sessions s JOIN users u ON u.id = s.user_id
    WHERE s.token_hash = ? AND s.revoked_at IS NULL AND s.expires_at > ?
  `).get(hash(token), now())
  return row || null
}

async function sendCode(email, code) {
  const apiKey = process.env.RESEND_API_KEY
  if (!apiKey) {
    if (!DEV_MODE) throw new Error('Email provider is required outside development mode')
    console.log(`[DEV] Login code for ${email}: ${code}`)
    return { dev: true }
  }
  const from = process.env.RESEND_FROM
  if (!from) throw new Error('RESEND_FROM is required when RESEND_API_KEY is set')
  const response = await fetch('https://api.resend.com/emails', {
    method: 'POST',
    headers: {
      authorization: `Bearer ${apiKey}`,
      'content-type': 'application/json'
    },
    body: JSON.stringify({
      from,
      to: [email],
      subject: 'Tu código de acceso a Mogmo',
      text: `Tu código de Mogmo es ${code}. Vence en 10 minutos. Si no lo pediste, ignora este mensaje.`,
      html: `<p>Tu código de acceso a <strong>Mogmo</strong> es:</p><p style="font-size:28px;letter-spacing:4px"><strong>${code}</strong></p><p>Vence en 10 minutos.</p>`
    })
  })
  if (!response.ok) {
    const detail = await response.text().catch(() => '')
    throw new Error(`resend_${response.status}:${detail.slice(0, 300)}`)
  }
  return { dev: false }
}

async function requestCode(req, res) {
  const body = await readBody(req)
  const email = normalizeEmail(body.email)
  if (!validEmail(email)) return json(res, 400, { error: 'invalid_email' })
  const cutoff = now() - 15 * 60 * 1000
  const recent = db.prepare('SELECT COUNT(*) AS c FROM login_codes WHERE email = ? AND created_at > ?').get(email, cutoff)
  if (recent.c >= 5) return json(res, 429, { error: 'too_many_requests' })
  db.prepare('UPDATE login_codes SET consumed_at = ? WHERE email = ? AND consumed_at IS NULL').run(now(), email)

  let user = db.prepare('SELECT id, email FROM users WHERE email = ?').get(email)
  if (!user) {
    const id = uid()
    db.prepare('INSERT INTO users (id, email, created_at) VALUES (?, ?, ?)').run(id, email, now())
    user = { id, email }
  }
  const code = String(randomInt(0, 1000000)).padStart(6, '0')
  const id = uid()
  const expires = now() + 10 * 60 * 1000
  db.prepare(`
    INSERT INTO login_codes (id, user_id, email, code_hash, expires_at, created_at)
    VALUES (?, ?, ?, ?, ?, ?)
  `).run(id, user.id, email, codeHash(email, code), expires, now())
  const sent = await sendCode(email, code)
  return json(res, 200, {
    ok: true,
    expiresIn: 600,
    ...(DEV_MODE && sent.dev ? { devCode: code } : {})
  })
}

async function verifyCode(req, res) {
  const body = await readBody(req)
  const email = normalizeEmail(body.email)
  const code = String(body.code || '').trim()
  if (!validEmail(email) || !/^\d{6}$/.test(code)) return json(res, 400, { error: 'invalid_input' })
  const row = db.prepare(`
    SELECT * FROM login_codes
    WHERE email = ? AND consumed_at IS NULL
    ORDER BY created_at DESC LIMIT 1
  `).get(email)
  if (!row || row.expires_at <= now()) return json(res, 400, { error: 'code_expired' })
  if (row.attempts >= 5) return json(res, 429, { error: 'too_many_attempts' })
  db.prepare('UPDATE login_codes SET attempts = attempts + 1 WHERE id = ?').run(row.id)
  if (row.code_hash !== codeHash(email, code)) return json(res, 400, { error: 'invalid_code' })

  db.prepare('UPDATE login_codes SET consumed_at = ? WHERE id = ?').run(now(), row.id)
  const token = randomBytes(32).toString('base64url')
  db.prepare(`
    INSERT INTO sessions (id, user_id, token_hash, created_at, expires_at)
    VALUES (?, ?, ?, ?, ?)
  `).run(uid(), row.user_id, hash(token), now(), now() + SESSION_DAYS * 86400000)
  return json(res, 200, { ok: true, token, email, expiresInDays: SESSION_DAYS })
}

function getSync(req, res, user) {
  const latest = db.prepare('SELECT revision, payload, created_at FROM snapshots WHERE user_id = ? ORDER BY revision DESC LIMIT 1').get(user.user_id)
  if (!latest) return json(res, 200, { revision: 0, payload: null })
  return json(res, 200, {
    revision: latest.revision,
    updatedAt: latest.created_at,
    payload: JSON.parse(latest.payload)
  })
}

async function putSync(req, res, user) {
  const body = await readBody(req)
  const payload = body.payload
  if (!payload || typeof payload !== 'object' || Array.isArray(payload) ||
      !Array.isArray(payload.accounts) || !Array.isArray(payload.movements) ||
      payload.accounts.length > 2000 || payload.movements.length > 200000) {
    return json(res, 400, { error: 'invalid_payload' })
  }
  const current = db.prepare('SELECT revision, payload, created_at FROM snapshots WHERE user_id = ? ORDER BY revision DESC LIMIT 1').get(user.user_id)
  const currentRevision = current?.revision || 0
  const baseRevision = Number(body.baseRevision || 0)
  if (baseRevision !== currentRevision) {
    return json(res, 409, {
      error: 'revision_conflict',
      revision: currentRevision,
      updatedAt: current?.created_at || null,
      payload: current ? JSON.parse(current.payload) : null
    })
  }
  const revision = currentRevision + 1
  const serialized = JSON.stringify(payload)
  db.prepare(`
    INSERT INTO snapshots (user_id, revision, payload, checksum, device_id, created_at)
    VALUES (?, ?, ?, ?, ?, ?)
  `).run(user.user_id, revision, serialized, hash(serialized), String(body.deviceId || ''), now())
  return json(res, 200, { ok: true, revision, updatedAt: now() })
}

function listRevisions(req, res, user) {
  const rows = db.prepare(`
    SELECT revision, checksum, device_id, created_at
    FROM snapshots WHERE user_id = ? ORDER BY revision DESC LIMIT 50
  `).all(user.user_id)
  return json(res, 200, { revisions: rows })
}

function getRevision(req, res, user, revision) {
  const row = db.prepare('SELECT revision, payload, created_at FROM snapshots WHERE user_id = ? AND revision = ?').get(user.user_id, revision)
  if (!row) return json(res, 404, { error: 'not_found' })
  return json(res, 200, { revision: row.revision, updatedAt: row.created_at, payload: JSON.parse(row.payload) })
}

const server = (() => {
  const keyPath = process.env.TLS_KEY || './certs/dev-key.pem'
  const certPath = process.env.TLS_CERT || './certs/dev-cert.pem'
  if (!existsSync(keyPath) || !existsSync(certPath)) {
    throw new Error(`TLS certificate not found. Run server/generate-dev-cert.sh or set TLS_KEY/TLS_CERT.`)
  }
  return https.createServer({ key: readFileSync(keyPath), cert: readFileSync(certPath) }, handler)
})()

async function handler(req, res) {
  try {
    const url = new URL(req.url, `https://${req.headers.host || 'localhost'}`)
    const pathname = url.pathname
    if (req.method === 'GET' && pathname === '/api/health') {
      return json(res, 200, { ok: true, service: 'mogmo-sync', time: now() })
    }
    if (req.method === 'POST' && pathname === '/api/auth/request-code') return await requestCode(req, res)
    if (req.method === 'POST' && pathname === '/api/auth/verify') return await verifyCode(req, res)
    if (req.method === 'POST' && pathname === '/api/auth/logout') {
      const token = bearer(req)
      if (token) db.prepare('UPDATE sessions SET revoked_at = ? WHERE token_hash = ?').run(now(), hash(token))
      return json(res, 200, { ok: true })
    }
    const user = auth(req)
    if (!user) return json(res, 401, { error: 'unauthorized' })
    if (req.method === 'GET' && pathname === '/api/sync') return getSync(req, res, user)
    if (req.method === 'PUT' && pathname === '/api/sync') return await putSync(req, res, user)
    if (req.method === 'GET' && pathname === '/api/sync/revisions') return listRevisions(req, res, user)
    const m = pathname.match(/^\/api\/sync\/revisions\/(\d+)$/)
    if (req.method === 'GET' && m) return getRevision(req, res, user, Number(m[1]))
    return json(res, 404, { error: 'not_found' })
  } catch (error) {
    const message = error instanceof Error ? error.message : 'unknown_error'
    const status = message === 'payload_too_large' ? 413 : message === 'invalid_json' ? 400 : 500
    console.error(error)
    return json(res, status, { error: message })
  }
}

const shutdown = () => {
  try { db.close() } catch {}
  server.close(() => process.exit(0))
}
process.on('SIGTERM', shutdown)
process.on('SIGINT', shutdown)

server.listen(PORT, HOST, () => {
  console.log(`Mogmo sync server listening on ${HOST}:${PORT} (${server instanceof https.Server ? 'https' : 'http'})`)
  if (DEV_MODE) console.warn('DEV_MODE=1: OTP codes are returned in API responses. Do not use in production.')
  console.log(`DB: ${DB_PATH}`)
})
