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

## Not yet verified or implemented

- No physical Android device test or emulator runtime test was performed. Native uploads, downloads, print-to-PDF, rotation and reconnect behaviour need target-device validation.
- EC2/Docker/Caddy deployment, production signing, external security review, concurrent-load testing and off-server backup restoration remain pending.
- Automatic interest accrual/amortisation and instalment reminders remain pending; the app currently stores interest terms and uses explicitly confirmed repayment allocations.
- Complete accounting extensions (fixed assets, depreciation, inventory, taxes), project-level access scopes, split receipts and spreadsheet import remain pending.

This is a working local MVP for review, not a production launch approval. Do not replace live books until the remaining business rules, opening balances and launch checks are agreed and verified.
