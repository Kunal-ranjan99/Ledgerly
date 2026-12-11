# Local validation — 11 December 2026

## Passed

- 19 automated accounting/access tests, executed with Node.js 24.15.0.
- Balanced borrowing and principal/interest/fee repayments; opening loans do not create cash.
- Customer invoices, receipts, advances and advance application; supplier bills and payments.
- Transfers, as-of reports, immutable originals and linked reversals; dependent-payment and backdated-overpayment protection.
- Correction-aware cash-flow reporting, excluding opening cash and internal transfers.
- Exact integer-paise inputs, request idempotency, cross-organisation and cross-project validation.
- Owner protection, optimistic concurrency, viewer restrictions, CSRF, account deactivation and session invalidation.
- Accountant submissions leave no posted ledger rows until approval. Approval validates current balances again and rolls back atomically on conflict.
- Browser sign-in, mobile dashboard at 390 × 844, desktop dashboard at 1280 × 900, report/team/approval screens.
- Browser expense entry for ₹123.45, detail inspection and linked reversal. Balances returned to their starting amounts; both records remain in the demo audit history.
- No browser console errors during inspected flows.
- Local backup passed SQLite integrity/foreign-key checks and all journals balanced (24 demo entries at the time of inspection).
- Android test APK compiled; v2/v3 signatures verified. Package `com.ledgerly.app.debug`, version 0.1.0, minimum API 26, target API 35. Separate package from a future release app.
- Loading feedback checked in the browser: refresh reports a busy state and disables the triggering button, then clears the indicator and restores the control. Entry dialog opens correctly; inspected flows produced no console errors.
- Android native page progress bar compiled into the updated APK; signatures verified again.
- Fresh deployment setup created an owner and clean organisation; subsequent checks recognised the existing owner.
- [GitHub Ubuntu validation](https://github.com/Kunal-ranjan99/Ledgerly/actions/runs/48737974179) passed all 19 tests, JavaScript and Bash syntax checks, Docker build, clean first-owner setup, repeat setup detection and container health check.

## Not yet verified or implemented

- No physical Android device test or emulator runtime test was performed. Native uploads, downloads, print-to-PDF, rotation and reconnect behaviour need target-device validation.
- Actual EC2 deployment and DNS/HTTPS certificate issuance, production signing, external security review, concurrent-load testing and off-server backup restoration remain pending. Docker build and app startup passed on the Ubuntu CI runner.
- Automatic interest accrual/amortisation and instalment reminders remain pending; the app currently stores interest terms and uses explicitly confirmed repayment allocations.
- Complete accounting extensions (fixed assets, depreciation, inventory, taxes), project-level access scopes, split receipts and spreadsheet import remain pending.

This is a working local MVP for review, not a production launch approval. Do not replace live books until the remaining business rules, opening balances and launch checks are agreed and verified.
