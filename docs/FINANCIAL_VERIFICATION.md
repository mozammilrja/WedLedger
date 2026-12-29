# Financial verification

The core finance suite passed all 35 tests. Coverage includes generated wedding ledgers, a 10,000-bill and payment case, separate grocery and catering accounting, private Mahr isolation, jewellery weights, purity and overflow handling. The tests use integer minor units for money. Run `scripts/test.sh core:finance` to repeat them.

These checks exercise calculation rules. A payment screenshot cannot establish receipt of funds. Check scanned amounts against the source before posting.
