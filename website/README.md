# Roz Budget website

The public website for the app at **https://rozbudget.download**: the home page, the user guide, the
privacy policy and terms that Google's Branding page asks for, and the public contact address
`hello@rozbudget.download`. The app is still called Roz Budget in code; the site already uses its future
name, Roz Budget.

Plain static files, no framework and no build step. Everything the browser loads comes from this
domain: no cookies, analytics, CDNs or web fonts from elsewhere.

```
public/                 what is served (Cloudflare Workers static assets)
  index.html            home page
  guide.html            user guide (from docs/USER_GUIDE.md, with the new name)
  privacy.html          privacy policy, including the Google user data section and Limited Use statement
  terms.html            terms of use
  404.html              served for unknown paths
  _headers              security headers (CSP, HSTS, frame and referrer rules) and cache times
  assets/css/site.css   the whole design system (Midnight Lime, dark only)
  assets/js/boot.js     adds the `js` class before first paint (blocking, one line)
  assets/js/site.js     all interaction; every section still reads fine without it
  assets/img/icons.svg  icon sprite, built from the app's own Material Symbols drawables
  assets/screens/       app screenshots: 720 px for phone frames, thumbs/ 360 px for the screen wall
  assets/fonts/         Unbounded and JetBrains Mono (SIL Open Font License, licences alongside)
brand/                  not served: oauth-logo-120.png for Google's Branding page, logo-1024.png
tools/                  screenshot capture and icon sprite scripts
www-redirect/           a tiny Worker that sends www.rozbudget.download to the apex domain
wrangler.jsonc          Cloudflare config for the site (Worker `rozbudget-site`)
```

## Preview and deploy

Wrangler needs Node 22.19 or newer. The machine's default nvm Node (22.13) is too old, so use Homebrew's:

```bash
export PATH=/opt/homebrew/bin:$PATH
cd website
npm install                 # once
npx wrangler dev            # http://localhost:8787 with the real _headers and 404 handling
npm run deploy              # publishes the site and the www redirect to the owner's Cloudflare account
```

`npx wrangler login` first if Wrangler isn't signed in. Both Workers use custom domains, so Cloudflare
manages their DNS records and certificates; the site Worker has no script (static assets only).

## Rules for editing pages

- **No inline styles or scripts.** The CSP is `style-src 'self'; script-src 'self'`, so `style="…"`
  attributes and `<style>`/`<script>` blocks are blocked. Put styles in `site.css`; set dynamic values
  from JS with `el.style.setProperty(…)` (CSSOM is allowed). SVG presentation attributes are fine.
- Doc pages share the home page's header and footer: change them in every HTML file.
- Sample figures must stay made up. They come from the benchmark build's seeded data, as do the
  screenshots. Never use real data or real totals (`scripts/privacy-scan.py` checks tracked files).
- Reveal animations are opt-in with `data-reveal`; `data-stagger="70"` on a parent staggers its children.
  Everything honours `prefers-reduced-motion`.
- After adding or removing an icon (`icons.svg#name` or `data-icon="name"`), rebuild the sprite:
  `python3 -I website/tools/build-sprite.py`.

## Screenshots

`website/tools/capture-screens.sh` drives the app on the test emulator (never a phone), sets the clock to
9:30 pm, shoots each screen by its labels and writes the WebPs. Use the benchmark build with its made-up
data:

```bash
./gradlew :app:assembleBenchmarkRelease
adb -s emulator-5554 install -r app/build/outputs/apk/benchmarkRelease/app-benchmarkRelease.apk
FRESH=1 website/tools/capture-screens.sh      # clears the bench app, shoots Welcome, seeds, shoots the rest
adb -s emulator-5554 uninstall app.rozbudget.bench
```

The current screenshots were shot before the rename (T76) from a throwaway worktree whose visible text already
said Roz Budget, so they match the app; reshoot them only when a screen's text or layout changes.

Backup & restore with Drive connected can't be shot without a Google account on the emulator, so it is
composed from the Roborazzi golden `feature/settings/src/test/screenshots/backup_connected_dark.png`.

## Domain and email (set up 19 Dec 2026)

- **Cloudflare, zone rozbudget.download:** Always Use HTTPS on, minimum TLS 1.2, DNSSEC on (the registrar
  publishes the DS record), Web Analytics off. The two Workers manage their own DNS records and certificates.
- **Incoming mail:** Email Routing forwards `hello@rozbudget.download` to the owner's personal Gmail. It is
  the only rule (no catch-all). Cloudflare manages the root MX and SPF records.
- **Outgoing mail:** Gmail sends as hello@ ("Send mail as", replying from the address a message was sent to)
  through Resend's SMTP: `smtp.resend.com`, port 587, user `resend`, password a Resend API key with sending
  access to this domain only. Resend's records: TXT `resend._domainkey` (DKIM) and `send` (a CNAME to
  Resend, for bounces). The free plan allows 100 emails a day.
- **DMARC is strict:** `_dmarc` holds `v=DMARC1; p=reject; sp=reject; adkim=s; aspf=s`, so receivers reject
  mail that claims to be from @rozbudget.download without this domain's DKIM signature. Before anything
  new sends as the domain (a newsletter tool, a contact form, another mailbox), set up its DKIM for
  `rozbudget.download`. Never add a second DMARC record: two cancel each other.
- **Google Auth Platform:** the Branding page's user support email is `hello@rozbudget.download`, a Google
  account made with "Use your existing email" (no Gmail inbox) and added to the Cloud project as an Owner.
  The developer contact stays the owner's Gmail, so Google's notices arrive even if the domain lapses.

## Owner steps still open

1. ~~Google Search Console~~ **Done 19 Dec:** domain property `rozbudget.download` verified by the owner's
   Gmail account (an Owner of the Cloud project, which Google requires; a Gmail login keeps working even if
   the domain lapses). The proof is a TXT record `google-site-verification=…` at the apex: keep it, or the
   verification lapses.
2. ~~Publish app~~ **Done 19 Dec: In production.** Google then shows "Your app requires verification":
   brand verification passed at once from the Verification Centre, and the branding is published (19 Dec).
   Before: **Google Auth Platform › Audience › Publish app** (Testing → In production). While the app is in
   Testing, Google ends the Drive connection after 7 days. `drive.file` is non-sensitive, so no security
   review is needed. Then submit brand verification if the Verification Center asks for it (a few days).

The Branding page is done: app name **Roz Budget**, logo `website/brand/oauth-logo-120.png`, home page
`https://rozbudget.download`, privacy policy `/privacy`, terms `/terms`, authorized domain
`rozbudget.download`.

## Keep the site and the app in step

The app was renamed to Roz Budget before release (T76): application ID `app.rozbudget`. The privacy policy
and guide describe it as it is now; keep them true when the app changes:

- Drive folder **Roz Budget Backups** (`sync/gdrive/.../di/DriveModule.kt`), named in the policy and guide.
- Backup file names (`rozbudget-backup-….rozbudget`) and the share sheet's text ("Roz Budget backup · …").
- The Google OAuth app name on the Branding page matches the site's name. Each application ID needs its own
  Android OAuth client (package name + signing SHA-1, from `docs/PROGRESS.md`); the Cloud project's display
  name is set in IAM & Admin › Settings, and its project ID can't change (users never see it).
