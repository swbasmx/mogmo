import { DatabaseSync } from 'node:sqlite'
import { mkdirSync } from 'node:fs'
import { resolve } from 'node:path'

const dbPath = process.env.DB_PATH || './data/mogmo.db'
const outDir = process.env.BACKUP_DIR || './backups'
mkdirSync(outDir, { recursive: true })
const stamp = new Date().toISOString().replaceAll(':', '-').replace(/\..+/, '')
const out = resolve(outDir, `mogmo-${stamp}.db`)
const db = new DatabaseSync(dbPath)
db.exec(`VACUUM INTO '${out.replaceAll("'", "''")}'`)
db.close()
console.log(`Backup written to ${out}`)
