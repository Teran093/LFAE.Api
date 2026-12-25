# Ministry Google account

How the ministry owns the Google Cloud project behind the dashboard's "Sign in with Google", on a
low budget. Nothing here is set up yet: development uses Isaac's personal Google account until the
first production deploy.

## The account

- The ministry's existing Gmail account, `conferenciaseuropeias@gmail.com`, owns the services
  (João, 2026-12-15). It replaces the first plan, a Google account on `staff@lifeforall-europe.org`:
  that mailbox lives on Hostinger and stops working when the Hostinger plan ends, unless the email
  is moved first (see Deployment in `RESTRUCTURE.md`).
- Turn on 2-step verification, and check that its recovery phone and email belong to the ministry
  or to someone who stays with it.

## The Google Cloud project

- Create it with the ministry's Gmail account. Google sign-in is free, and the basic scopes
  (`openid` and `email`) need no review by Google.
- **The account isn't shared for daily work.** Add Isaac's and João's personal Google accounts to
  the project as owners; each works with their own. The ministry's account only owns the project,
  so it stays with the ministry if either of them leaves.
- Keep the account's password and recovery codes in a shared password manager (Bitwarden is free
  for two people), not in anyone's memory or in WhatsApp.

## Another option: Google Workspace for Nonprofits

Google offers Workspace free to nonprofit organizations: `@lifeforall-europe.org` mail in Gmail,
shared Drive, etc. It requires the ministry to be registered as a nonprofit, and it means moving
the mail away from Hostinger. It's a bigger change and isn't needed for the login. Check the
requirements before counting on it.
