# Deployment options

**Superseded on 2026-12-02:** João has no budget and no time to maintain a server, so the plan is now
managed free plans (Cloud Run, Neon, R2). See "Deployment" in `RESTRUCTURE.md`. This file is kept
for the prices and sources of the other options.

Prices were checked on 2026-12-02, mostly from third-party comparison sites, and several providers
raised them during 2026. They are rough, usually without VAT: **check the provider's own pricing
page before deciding.**

## What we need

- **Website:** Angular with SSR. Nine pages are prerendered (static files); the home, events,
  churches and resources render on each request. The dashboard renders in the browser. The contact
  form runs in the server code (`src/server.ts` in the client).
- **API:** Spring Boot needs about 512 MB–1 GB of RAM and should always be on: waking a sleeping
  JVM takes about 30 s or more.
- **Database:** small. Church images are stored in it: about 30 MB for 15 churches.
- **Data in the EU** makes GDPR easier.
- **Off-site backups** of the database.

## Website

| Option                                      | Cost                                      | Notes                                                                                                                                                                                                                                                                                                                                                         |
| ------------------------------------------- | ----------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Cloudflare Workers** (current test setup) | Free plan, or **$5/month** (Workers Paid) | The free plan allows 100,000 requests a day but only **10 ms of CPU per request**. Angular SSR pages (home, events, churches, resources) will likely go over it and fail with error 1102, so plan for Workers Paid. Static files are free and unlimited on both plans. Needs the domain's DNS on Cloudflare (free; the domain stays registered at Hostinger). |
| **On the same VPS as the API**              | Included in the VPS                       | Needs porting `server.ts` and the contact form from Workers to Node (`@angular/ssr/node`), and updating the client's `CLAUDE.md`. Needs a VPS with about 4 GB of RAM. The DNS can stay at Hostinger.                                                                                                                                                          |

## API and database

### A. A VPS we maintain

The same Docker Compose as local (API, PostgreSQL, Caddy for HTTPS). Every plan below has about
2 vCPU and 4 GB of RAM (enough for the API, the database and, if needed, the website).

| Provider                       | Price (2 vCPU, 4 GB)                                             | Notes                                                                                           |
| ------------------------------ | ---------------------------------------------------------------- | ----------------------------------------------------------------------------------------------- |
| **OVHcloud** VPS-1             | about €4.49/month, €3.81/month paid yearly                       | France. Sources disagree after a 2026 price rise (one says €6.49).                              |
| **Netcup** VPS                 | about €4.92/month                                                | Germany. One source gives €9.50 with VAT.                                                       |
| **Hetzner** CX23 / CAX11 (ARM) | €5.49 / €5.99 per month, + €0.50 for IPv4                        | Germany/Finland. Prices rose twice in 2026; these plans were often out of stock in autumn 2026. |
| **Contabo** Cloud VPS          | about €5.50/month (4 vCPU, 8 GB)                                 | Germany. More resources for the price; weaker reputation for performance and support.           |
| **Hostinger** KVM 1 / KVM 2    | $6.49 / $8.99 per month at first, **$11.99 / $14.99 on renewal** | Same company as the domain and the mail. The renewal price is what counts.                      |

We maintain it: system updates (automatic security updates), firewall and SSH keys only, daily
database backups sent off the server, and a free uptime monitor.

### B. Managed platforms (little maintenance)

| Platform             | Price for our case                                                          | Notes                                                                                                                                    |
| -------------------- | --------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------- |
| **Render**           | API Standard $25 (1 CPU, 2 GB) + Postgres from $6                           | Starter ($7, 512 MB) is tight for Spring Boot. The free plan sleeps after 15 minutes and its Postgres expires after 30 days: not usable. |
| **Railway**          | Hobby $5/month including $5 of usage; a JVM with 1 GB likely ends at $10–20 | Pay per use (about $20 per vCPU and $10 per GB of RAM a month). No spending cap unless you set one.                                      |
| **Fly.io**           | Machine with 1 GB about $7–9/month; Managed Postgres $38/month              | No free plan. Their managed database is expensive for this size.                                                                         |
| **Koyeb**            | Reportedly $29/month (Pro) for new accounts since Feb 2026                  | Its old free plan seems closed to new accounts.                                                                                          |
| **Google Cloud Run** | Free if it scales to zero; about $46/month always on                        | Scaling to zero means JVM cold starts. Still needs a database elsewhere.                                                                 |

### C. Free plans

| Service                                | Limits                                                                                                                                           | Verdict                                                                           |
| -------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------- |
| **Oracle Cloud Always Free** (ARM VPS) | Now 2 OCPU / 12 GB (was 4 / 24). Reclaims idle instances (under 20% use over 7 days). Often out of capacity; reports of sudden account closures. | Too risky for the ministry's site.                                                |
| **Neon** (Postgres only)               | 0.5–1 GB, sleeps after 5 minutes idle, 6 hours of restore history                                                                                | Fits the size, but sleeps and has weak backups. Could pair with a small API host. |
| **Supabase** (Postgres only)           | 500 MB, paused after a week without activity, no automatic backups                                                                               | Not for production.                                                               |

### D. Nonprofit programs

- **Microsoft for Nonprofits:** about **$2,000 a year of Azure credits** for eligible nonprofits,
  worldwide. Needs the ministry registered as a nonprofit and validated, plus a card for usage
  above the credit. Would cover a VPS and a managed database. Eligibility for churches outside the
  US isn't clear: check it in the registration.
- **Google for Nonprofits:** Google's page for Spain lists religious organisations as eligible
  (registered charity, validated by Goodstack). It gives Workspace (Gmail, Drive), not cloud
  hosting. See [google-account.md](google-account.md).

## Backups

Off-site storage for the daily database dumps:

- **Cloudflare R2:** 10 GB free, then $0.015 per GB a month. No egress fees.
- **Backblaze B2:** first 10 GB free, then $6.95 per TB a month.

Either is free at our size (a dump is a few tens of MB).

## Rough monthly totals

| Combination                                                                      | Monthly cost              | Maintenance                                     |
| -------------------------------------------------------------------------------- | ------------------------- | ----------------------------------------------- |
| **Website on Workers Paid + API and database on a VPS** (OVH, Netcup or Hetzner) | about €10                 | Server: ours                                    |
| **Everything on one VPS**                                                        | about €5–8                | Server: ours; port the client to Node first     |
| Website on Workers Paid + API on Railway + database on Railway                   | about $15–25              | Almost none                                     |
| Website on Workers Paid + API and database on Render                             | about $36                 | Almost none                                     |
| Azure with nonprofit credits                                                     | $0 while the credits last | Depends on the services used; needs eligibility |

## Recommendation

**Website on Workers Paid, API and database on a small EU VPS** (OVH, Netcup or Hetzner, by price
and stock on the day), about €10 a month. The client is already built for Workers, the VPS runs the
same Docker Compose as development, and data stays in the EU. If nobody can look after a server,
Railway is the cheapest managed alternative. If the ministry qualifies, the Azure nonprofit credits
are worth applying for either way.

Before moving the website: test the deployed site on the Workers free plan and check the logs for
CPU limit errors (1102), to confirm whether Workers Paid is really needed.

## Sources

- Hetzner: [eucloudcost.com](https://www.eucloudcost.com/providers/hetzner/), [trackvps.com](https://trackvps.com/hetzner-price-increase), [bitdoze.com](https://www.bitdoze.com/hetzner-cloud-cost-optimized-plans/)
- OVHcloud: [trackvps.com](https://trackvps.com/ovh-vps), [vmheaven.io](https://vmheaven.io/blog/comparisons/ovh-vs-hetzner), [eucloudcost.com](https://www.eucloudcost.com/cheapest-vps-europe/)
- Netcup and Contabo: [eucloudcost.com](https://www.eucloudcost.com/compare/contabo-vs-netcup/), [rackdiff.com](https://rackdiff.com/en/compare/contabo-vs-netcup)
- Hostinger: [hostingpickers.com](https://hostingpickers.com/blog/hostinger-vps-plans), [hostingdive.com](https://hostingdive.com/hostinger-vps-real-cost/)
- Render: [actualdatabase.com](https://actualdatabase.com/render-free-vs-starter-pricing/), [temps.sh](https://temps.sh/blog/render-pricing-2026)
- Railway: [budgetforge.dev](https://www.budgetforge.dev/tools/railway-pricing-2026), [nayankyada.com](https://nayankyada.com/blog/railway-pricing-2026-free-tier-limits-usage-costs-when-to-upgrade)
- Fly.io: [fly.io/pricing](https://fly.io/pricing.md), [Fly Managed Postgres](https://fly.io/docs/mpg/), [dev.to](https://dev.to/pavel-hostim/flyio-pricing-2026-what-changed-on-1-october-and-what-it-costs-in-europe-1pjl)
- Koyeb: [Koyeb pricing FAQ](https://www.koyeb.com/docs/faqs/pricing), [toolfreebie.com](https://toolfreebie.com/koyeb-free-tier-alternatives/)
- Google Cloud Run: [dev.to](https://dev.to/abhijais1/google-cloud-run-pricing-explained-request-vs-instance-billing-in-2026-2jpe), [cloudcostcutter.cloud](https://cloudcostcutter.cloud/article/cloud-run-cost-optimization-cpu-concurrency-gpu-cuds-2026)
- Oracle Cloud: [bestusavps.com](https://bestusavps.com/reviews/oracle-cloud/), [epifive.com](https://www.epifive.com/blog/oracle-cloud-always-free-tier-what-you-get)
- Neon: [agentdeals.dev](https://agentdeals.dev/vendor/neon), [toolpick.dev](https://www.toolpick.dev/tools/neon)
- Supabase: [supabase.com/pricing](https://supabase.com/pricing), [mykavo.app](https://mykavo.app/blog/supabase-free-tier-limits)
- Cloudflare Workers: [limits](https://developers.cloudflare.com/workers/platform/limits), [pricing](https://developers.cloudflare.com/workers/platform/pricing/)
- Cloudflare R2: [pricing](https://developers.cloudflare.com/r2/platform/pricing/); Backblaze B2: [pricing](https://www.backblaze.com/cloud-storage/pricing)
- Microsoft for Nonprofits: [FAQ](https://www.microsoft.com/en-us/nonprofits/faq), [offers guide (PDF)](https://www.microsoft.com/content/dam/microsoft/msc/documents/presentations/nonprofits/pdfs/Microsoft-Nonprofit-Offers-Guide.pdf)
- Google for Nonprofits: [eligibility for Spain](https://support.google.com/nonprofits/answer/3215869?hl=en-GB&co=GENIE.CountryCode%3DES)
