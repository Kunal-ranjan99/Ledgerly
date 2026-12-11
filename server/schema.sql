PRAGMA journal_mode = WAL;
PRAGMA foreign_keys = ON;
PRAGMA busy_timeout = 5000;
CREATE TABLE IF NOT EXISTS users (
 id TEXT PRIMARY KEY, name TEXT NOT NULL, email TEXT NOT NULL UNIQUE COLLATE NOCASE,
 password TEXT NOT NULL, role TEXT NOT NULL CHECK(role IN ('owner','admin','accountant','viewer')),
 active INTEGER NOT NULL DEFAULT 1, orgs TEXT NOT NULL DEFAULT '[]', version INTEGER NOT NULL DEFAULT 1,
 created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS sessions (id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id), csrf TEXT NOT NULL, expires INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS organisations (id TEXT PRIMARY KEY, name TEXT NOT NULL, version INTEGER NOT NULL DEFAULT 1);
CREATE TABLE IF NOT EXISTS projects (id TEXT PRIMARY KEY, org_id TEXT NOT NULL REFERENCES organisations(id), name TEXT NOT NULL, location TEXT NOT NULL DEFAULT '', budget INTEGER NOT NULL DEFAULT 0, version INTEGER NOT NULL DEFAULT 1);
CREATE TABLE IF NOT EXISTS parties (id TEXT PRIMARY KEY, org_id TEXT NOT NULL REFERENCES organisations(id), name TEXT NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('customer','lender','supplier','other')), contact TEXT NOT NULL DEFAULT '', version INTEGER NOT NULL DEFAULT 1);
CREATE TABLE IF NOT EXISTS accounts (id TEXT PRIMARY KEY, org_id TEXT NOT NULL REFERENCES organisations(id), name TEXT NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('bank','cash')), version INTEGER NOT NULL DEFAULT 1);
CREATE TABLE IF NOT EXISTS loans (id TEXT PRIMARY KEY, org_id TEXT NOT NULL REFERENCES organisations(id), project_id TEXT REFERENCES projects(id), party_id TEXT NOT NULL REFERENCES parties(id), name TEXT NOT NULL, start_date TEXT NOT NULL, due_date TEXT, version INTEGER NOT NULL DEFAULT 1);
CREATE TABLE IF NOT EXISTS loan_terms (id TEXT PRIMARY KEY, loan_id TEXT NOT NULL REFERENCES loans(id), effective_date TEXT NOT NULL, method TEXT NOT NULL, rate TEXT NOT NULL, period TEXT NOT NULL, compounding TEXT NOT NULL, schedule TEXT NOT NULL, reason TEXT NOT NULL, created_by TEXT NOT NULL REFERENCES users(id), created_at TEXT NOT NULL, UNIQUE(loan_id,effective_date));
CREATE TABLE IF NOT EXISTS entries (
 id TEXT PRIMARY KEY, org_id TEXT NOT NULL REFERENCES organisations(id), project_id TEXT REFERENCES projects(id),
 party_id TEXT REFERENCES parties(id), loan_id TEXT REFERENCES loans(id), kind TEXT NOT NULL, date TEXT NOT NULL,
 amount INTEGER NOT NULL, principal INTEGER NOT NULL DEFAULT 0, interest INTEGER NOT NULL DEFAULT 0, fees INTEGER NOT NULL DEFAULT 0,
 account_id TEXT REFERENCES accounts(id), to_account_id TEXT REFERENCES accounts(id), category TEXT NOT NULL DEFAULT '',
 reference TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', request_key TEXT NOT NULL UNIQUE, payload_hash TEXT NOT NULL,
 created_by TEXT NOT NULL REFERENCES users(id), created_at TEXT NOT NULL, reverses TEXT UNIQUE REFERENCES entries(id)
);
CREATE TABLE IF NOT EXISTS lines (id INTEGER PRIMARY KEY, entry_id TEXT NOT NULL REFERENCES entries(id), code TEXT NOT NULL, account_id TEXT REFERENCES accounts(id), amount INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS idx_entries_org_date ON entries(org_id,date);
CREATE INDEX IF NOT EXISTS idx_entries_loan ON entries(loan_id,date);
CREATE INDEX IF NOT EXISTS idx_lines_entry ON lines(entry_id);
CREATE TABLE IF NOT EXISTS approvals (
 id TEXT PRIMARY KEY, org_id TEXT NOT NULL REFERENCES organisations(id), payload TEXT NOT NULL,
 request_key TEXT NOT NULL UNIQUE, payload_hash TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','approved','rejected')),
 submitted_by TEXT NOT NULL REFERENCES users(id), submitted_at TEXT NOT NULL,
 reviewed_by TEXT REFERENCES users(id), reviewed_at TEXT, reason TEXT NOT NULL DEFAULT '', entry_id TEXT REFERENCES entries(id)
);
CREATE TABLE IF NOT EXISTS audit (id INTEGER PRIMARY KEY, user_id TEXT REFERENCES users(id), action TEXT NOT NULL, entity TEXT NOT NULL, entity_id TEXT NOT NULL, org_id TEXT, before_json TEXT, after_json TEXT, reason TEXT NOT NULL DEFAULT '', created_at TEXT NOT NULL);
CREATE TRIGGER IF NOT EXISTS immutable_entries_update BEFORE UPDATE ON entries BEGIN SELECT RAISE(ABORT,'Posted entries are immutable'); END;
CREATE TRIGGER IF NOT EXISTS immutable_entries_delete BEFORE DELETE ON entries BEGIN SELECT RAISE(ABORT,'Posted entries are immutable'); END;
CREATE TRIGGER IF NOT EXISTS immutable_lines_update BEFORE UPDATE ON lines BEGIN SELECT RAISE(ABORT,'Ledger lines are immutable'); END;
CREATE TRIGGER IF NOT EXISTS immutable_lines_delete BEFORE DELETE ON lines BEGIN SELECT RAISE(ABORT,'Ledger lines are immutable'); END;
CREATE TRIGGER IF NOT EXISTS immutable_audit_update BEFORE UPDATE ON audit BEGIN SELECT RAISE(ABORT,'Audit history is immutable'); END;
CREATE TRIGGER IF NOT EXISTS immutable_audit_delete BEFORE DELETE ON audit BEGIN SELECT RAISE(ABORT,'Audit history is immutable'); END;
