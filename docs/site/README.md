# Spendly site (home page and privacy policy)

Needed on Google's Branding page before the Drive app moves to In production (T50). Plain static files,
no external requests: host the folder anywhere that serves HTML over HTTPS.

Before publishing:

- Replace `CONTACT_EMAIL` (both pages) with the contact address you want public.
- The policy describes the app as of Phase 4. It relies on these Phase 4 features existing in the release
  first: Connect/Disconnect Google Drive, "Delete all data" (P4-05), the local crash log (T18, P4-05).
- Update "Last updated" in `privacy.html` whenever the policy changes.
