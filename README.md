# Ledgerly

A multi-user finance workspace with a native Android app built in Kotlin and Jetpack Compose, a browser dashboard and a shared Node.js server. The Android app has native screens, Canvas charts, forms, navigation and encrypted session storage. It contains no WebView. The server database is authoritative; entries require a connection.

## What works

- Dashboard with cash flow charts, expense breakdown, account balances, receivables, loan principal, recorded loan maturity dates and project profit/loss.
- Organisations, projects and project expense budgets; customer, lender and supplier contacts; cash and bank accounts.
- Loans with per-loan interest method, monthly/yearly rate period, payment frequency and effective-dated terms history. Interest and fees are explicitly entered during repayment, not automatically accrued.
- Income/invoices, customer receipts, advances and advance application; paid expenses, unpaid bills and supplier payments; borrowing, repayments, owner capital/withdrawals and account transfers.
- Separate opening entries for cash, loans, receivables and payables. Opening loans never inflate current cash.
- Integer-paise double-entry ledger, as-of-date balance sheet and cumulative profit/loss, project profitability, full transaction CSV export, browser/native print-to-PDF.
- User creation/editing, roles, organisation access, activation/deactivation, password changes and session revocation. Owner protection and optimistic locking on editable master records.
- Append-only posted entries, linked reversals, user/time/before/after audit history, duplicate-submit protection and cross-organisation validation.
- Accountant entries enter a review queue without affecting balances. Owners/admins approve or reject with a recorded decision; approval revalidates balances atomically. Owners/admins post directly and perform reversals. Historical submissions retain their original author alongside the approving user.
- PDF/JPEG/PNG attachments up to 5 MB each, ten per transaction. Downloads require authentication.
- Light/dark mode, responsive navigation, accessible labels, keyboard-operable details, automatic refresh every 30 seconds when no form is open.
- Button loading spinners, request progress, page/dialog transitions, staggered dashboard cards, chart animations and click feedback. Reduced-motion preferences disable decorative animation; background polling stays quiet.

## Run locally

Requires **Node.js 24.15.x**, which provides the SQLite API used here. There are no npm dependencies.

```powershell
cd path\to\ledgerly
.\Start-Local.ps1
```

Open `http://127.0.0.1:8787`. The generated local demo credentials are supplied separately, outside this repository. Demo records are fictional, not imported from the sample spreadsheet.

For a fresh database, set `OWNER_NAME`, `OWNER_EMAIL`, `OWNER_PASSWORD` (12–128 characters), and `ORG_NAME`, then run `node server/init.mjs`. Set `SEED_DEMO=1` only for a demonstration database. Initialisation refuses to overwrite an existing owner. Remove the password environment variable immediately afterward. No default password is embedded in the code.

On a phone connected to the same Wi-Fi, run `Start-Local.ps1 -LAN` and enter `http://COMPUTER-LAN-IP:8787` in the debug APK. The Android emulator uses `http://10.0.2.2:8787`. Windows Firewall may require a private-network rule for port 8787. The app needs the server running; the APK does not contain the database or run the server on the phone.

## Android build

The `android` directory contains the **native Kotlin + Jetpack Compose app (v0.2.0)**. Open it in Android Studio or use the checked-in, checksum-verified Gradle 8.14.5 wrapper with JDK 17+ and Android SDK 35:

```bash
cd android
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

On Windows, use `.\build-local.ps1` or `.\gradlew.bat`. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The Native Android GitHub workflow builds and lints the APK, runs money/date tests and exercises sign-in/navigation on an Android 35 emulator using a mock server. Test fixtures never connect to the live workspace.

The native debug package is `com.ledgerly.app.native.debug`, so it can coexist with the old WebView test app. Install the **native** APK, connect to `https://ledgerly.novaiq.in` and sign in with your existing server account. No database migration or server reinstall is needed. APKs produced on different machines may have different debug signing certificates; uninstall the previous native debug client if Android reports a signature conflict. Server records are unaffected.

Native features include sign-in, light/dark themes, animated dashboard charts, loans/terms, financial entry review, project/customer/account management, user access, approvals, reversals, audit details, attachments and CSV/PDF exports. Dates use native pickers; files use the Android document picker. Active form drafts and idempotency keys survive rotation in memory; they are not saved across process termination. Financial data is fetched from the server and is not stored as an offline ledger. Sessions are encrypted with Android Keystore; passwords are never persisted.

The debug build accepts HTTP for local testing. Release builds require HTTPS. Production release signing is deliberately not configured; keep release keys outside Git. The browser dashboard remains available independently, but it is not used to render Android screens.

## Tests and backup

```powershell
npm test
npm run backup
node server/verify-backup.mjs backups/TIMESTAMP/ledgerly.db
```

Tests cover balanced borrowing/repayment, opening balances, income versus receipts, advances, payables, transfers, idempotency, invalid money/dates, linked corrections, backdated overpayments, cross-project restrictions, effective-dated terms, role/scope isolation, CSRF and inactive-session rejection.

Backup uses SQLite's online backup API and copies attachments into the same backup folder. Attachment additions are immutable. For a perfectly coordinated snapshot, schedule the backup during a short maintenance window. Copy backups off the server, encrypt them, set a retention policy and regularly test restoration. Backups are not automatically scheduled in this release.

## GitHub and Ubuntu EC2

The configured production domain is **https://ledgerly.novaiq.in**. New Android installations prefill this address, and the installer uses it when you press Enter at the domain prompt. Existing saved Android server settings and server `.env` configuration are preserved. Point this hostname's DNS to your EC2 public IP before HTTPS setup.

Repository: https://github.com/Kunal-ranjan99/Ledgerly

On an **Ubuntu 22.04, 24.04, 26.04 or 26.10 EC2 instance**, point a domain/subdomain at its public IP (prefer an Elastic IP). Allow inbound TCP 80 and 443 in the EC2 security group; restrict SSH to your IP. Keep port 8787 closed. Private repositories require GitHub authentication when cloning. These releases are listed in Docker's official Ubuntu support documentation; the installer uses your actual release codename for its package repository.

```bash
sudo apt-get update && sudo apt-get install -y git
git clone https://github.com/Kunal-ranjan99/Ledgerly.git
cd Ledgerly
sudo bash install.sh
```

The single installer prompts for the domain, administrator name/email/password and organisation. It installs Docker Engine and Compose from the [official Docker apt repository](https://docs.docker.com/engine/install/ubuntu/), builds the app, creates a clean database, starts the services with restart policies and checks app health. Caddy obtains HTTPS automatically when DNS and ports are reachable. Administrator passwords are passed over standard input and never saved in .env or command arguments. Your local demo records are not uploaded.

Open the HTTPS URL printed by the script and use the administrator account you entered. Enter the same URL in the Android app's server settings. The server must remain running for all users to share data. The installer requires a domain; it does not expose financial sessions over public plain HTTP.

For updates, run from the same clone:

```bash
git pull --ff-only
sudo bash install.sh
```

Reruns preserve the existing owner and Docker data volumes and back up a running app before rebuilding. Never run `docker compose down -v` on this server: it deletes the named data volumes. For operational checks use `sudo docker compose ps` and `sudo docker compose logs --tail=100 app proxy`. Copy backups off EC2 and test restoring them; automated off-server backup storage is not configured by this installer.

The GitHub workflow runs the accounting tests, Bash syntax check, Docker build, first-owner setup, repeat-setup check and container health check on Ubuntu. Actual EC2 DNS, security-group and certificate issuance still require verification on your instance.

## Scope and launch gates

This is a **tested local MVP**, not a claim of production certification. Before real financial use:

- Review the accounting model with the business's accountant and reconcile complete opening balances. The current balance sheet excludes fixed assets, depreciation, inventory, GST/TDS/tax calculations and unposted accrued interest.
- Agree exact interest conventions: day counts, partial months, rounding, compounding dates, prepayment allocation, rate changes and penalties. Automatic accrual/amortisation is intentionally absent until those rules are specified and verified.
- Add detailed instalment schedules, automatic reminders, project-level permission scopes, receipt splitting, invoice allocation and spreadsheet import/reconciliation as required. The current access boundary is organisation-wide, and one entry belongs to one project.
- Perform security review, load testing, device testing and a backup-restore drill. Malware scanning for attachments and MFA are not yet included. Attachments should only be opened from trusted staff.
- The single-server SQLite/WAL design is suitable for a small pilot. Load-test the actual concurrency before launch; migrate to a managed database before running multiple app replicas. Do not put the SQLite database on network storage.
- Test the native app on target physical devices, including attachments, document export, connection recovery and session expiry. Emulator checks use a mock server; no physical Android device or live financial transaction was used for automated UI testing.

## Implementation references

- [Android WebView guidance](https://developer.android.com/develop/ui/views/layout/webapps/webview)
- [Node.js 24 SQLite API](https://nodejs.org/download/release/v24.14.0/docs/api/sqlite.html)
