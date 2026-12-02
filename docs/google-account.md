# Ministry Google account

How the ministry owns the Google Cloud project behind the dashboard's "Sign in with Google", on a
low budget. Nothing here is set up yet: development uses Isaac's personal Google account until the
first production deploy.

## The account

- No Gmail and no payment needed: create a free Google account with the existing address
  `staff@lifeforall-europe.org`, choosing "Use my current email address instead". The verification
  code arrives in the Hostinger webmail.
- The mail stays on Hostinger. The Google account is only used to sign in to Google services.

## The Google Cloud project

- Create it with the `staff@` account. Google sign-in is free, and the basic scopes (email and
  name) don't need a credit card.
- **The account isn't shared for daily work.** Add Isaac's and João's personal Google accounts to
  the project as owners; each works with their own. `staff@` only owns the project, so it stays
  with the ministry if either of them leaves.
- Keep the account's password and recovery codes in a shared password manager (Bitwarden is free
  for two people), not in anyone's memory or in WhatsApp.

## Another option: Google Workspace for Nonprofits

Google offers Workspace free to nonprofit organizations: `@lifeforall-europe.org` mail in Gmail,
shared Drive, etc. It requires the ministry to be registered as a nonprofit, and it means moving
the mail away from Hostinger. It's a bigger change and isn't needed for the login. Check the
requirements before counting on it.
