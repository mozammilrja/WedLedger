# Information only the owner can give

Nothing here was guessed. Fill in the right column, once; then every page can be completed from it. These are drafts: have them checked by a lawyer, in particular for India's Digital Personal Data Protection Act, before you publish.

## 1. Placeholders in the pages

| Placeholder | What is needed | Where it stands | Your answer |
|---|---|---|---|
| `[[OWNER_NAME]]` | Legal name of the person or company responsible | `privacy.html`, `terms.html`, `PRIVACY_POLICY.md` | |
| `[[OWNER_ADDRESS]]` | Postal address for legal contact. It becomes public | `privacy.html`, `PRIVACY_POLICY.md` | |
| `[[CONTACT_EMAIL]]` | An address you read regularly. It becomes public; better not your private or work one | `privacy.html` (2×), `terms.html`, `delete-account.html`, `hi.html`, `PRIVACY_POLICY.md` (2×) | |
| `[[DATE]]` | The day the texts take effect | `privacy.html`, `terms.html`, `PRIVACY_POLICY.md` | |
| `[[GOVERNING_LAW]]` | One sentence: which country's law and which courts | `terms.html` | |

The web pages are in `hosting/public/`, the Markdown file in `docs/`. The placeholders are 16 in all: 11 on the web pages and 5 in the Markdown file. Check afterwards:

```bash
grep -rn '\[\[' hosting/public docs/PRIVACY_POLICY.md   # must print nothing
```

## 2. Commitments that already stand in the drafts

They bind you once published. Confirm each one or have it changed.

| Page | Promise | Can you keep it? |
|---|---|---|
| Delete account | Requests by email are carried out **within 30 days** and confirmed. This is manual work in the Firebase console | |
| Privacy | Data goes only to Google; no advertising, no profiling, nothing sold | |
| Privacy | Records in the cloud stay until the user deletes them; there is no automatic end | |
| Terms | The app is free | |
| Terms | The cloud service ends only "with reasonable notice" | |
| Terms | Provided as it is; liability only limited as far as the law allows | |
| Privacy | Meant for adults, not directed at children | |

## 3. Decisions the texts still lack

| Question | Why | Your answer |
|---|---|---|
| Who handles complaints about personal data, and in what time? | Indian law expects a named way to complain; the draft has only the email address | |
| Shall the privacy policy, terms and deletion page also exist in Hindi? | The app is in both languages; only the short page `hi.html` is in Hindi | |
| Region of the database (proposal: Mumbai, `asia-south1`) | Can't be changed later, and may be named in the policy | |

## 4. For accounts and stores

| Needed for | Information | Your answer |
|---|---|---|
| Website and Play | Domain, or the free address `….web.app` | |
| Google Play | Developer name shown publicly, verified identity, support email, address | |
| Signing certificate | Name and country you want in it. Everyone can read them in the app | |
| Firebase and Google consent screen | Support email, app name, logo | |
| Licence | Your choice from [LICENCE_AUDIT.md](LICENCE_AUDIT.md) | |
