# Roz Budget website

The public website for the app at **https://rozbudget.download**: the home page, the user guide, the
privacy policy and terms that Google's Branding page asks for, and the public contact address
`hello@rozbudget.download`. The app is still called Spendly in code; the site already uses its future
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
adb -s emulator-5554 uninstall app.spendly.bench
```

Until the app itself is renamed, its screens say Spendly: the current screenshots came from a bench build
made in a throwaway worktree with the user-visible name changed to Roz Budget (strings only).

Backup & restore with Drive connected can't be shot without a Google account on the emulator, so it is
composed from the Roborazzi golden `feature/settings/src/test/screenshots/backup_connected_dark.png`.

## Owner steps outside this repo

1. **Contact email.** Cloudflare dashboard › rozbudget.download › Email › Email Routing › Get started:
   create `hello@rozbudget.download`, forward it to your inbox, and confirm the verification email.
   Cloudflare adds the MX and SPF records itself.
2. **Always Use HTTPS.** SSL/TLS › Edge Certificates › Always Use HTTPS: on (plain `http://` links then
   redirect; the site already sends HSTS).
3. **Web Analytics (optional).** Cloudflare had switched on its Web Analytics beacon for this domain. The
   site's `Cache-Control: no-transform` header keeps it out of the pages, but you can also turn it off in
   Analytics & Logs › Web Analytics, so the dashboard matches the privacy policy.
4. **Google Search Console.** Add the domain property `rozbudget.download` and verify it (Cloudflare can
   add the TXT record for you when Search Console offers it). Google uses this to accept the domain on
   the Branding page.
5. **Google Auth Platform › Branding** (project "Spendly"): app name **Roz Budget**, logo
   `website/brand/oauth-logo-120.png`, user support email (your Google account), home page
   `https://rozbudget.download`, privacy policy `https://rozbudget.download/privacy`, terms
   `https://rozbudget.download/terms`, authorized domain `rozbudget.download`, developer contact email.
   Then **Audience › Publish app** (Testing → In production). `drive.file` is non-sensitive, so no
   security review is needed; brand verification may take a few days.

## When the app is renamed

The privacy policy and guide already describe the renamed app. Keep them true:

- Drive folder: the policy says **Roz Budget Backups**; the app still creates `Spendly Backups`
  (`sync/gdrive/.../di/DriveModule.kt`). Change both together, or change the policy.
- Backup file names and the share sheet's text ("Spendly backup · …").
- The Google OAuth app name on the Branding page must match the site's name.
- Recapture the screenshots after the rename only if visible text changes (they already show Roz Budget).
