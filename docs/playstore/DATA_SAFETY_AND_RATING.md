# Google Play Data Safety & Content Rating Preparation — PDFHelperr

## 1. Data Safety Form Answers (Play Console)

### Does your app collect or share any of the required user data types?
**Yes** — ONLY if ads or subscription verification are active (because AdMob SDK collects advertising/diagnostic signals on the free tier, and subscription purchase tokens are transmitted to the verification backend). **Zero PDF document contents or personal files are ever collected or shared.**

### Is all user data collected by your app encrypted in transit?
**Yes** — Release builds enforce HTTPS (`usesCleartextTraffic=false` in release; cleartext allowed only in debug builds for local development).

### Do you provide a way for users to request that their data be deleted?
**Yes** — Users can clear local history in-app, uninstall the app for local data, and email `gitsatish@gmail.com` for backend subscription audit inquiries. No user accounts exist.

### Data Types Breakdown
| Category | Data Type | Collected | Shared | Purpose | Ephemeral / Notes |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Files and docs** | PDFs / Images | **No** | **No** | Processed 100% locally via Android SAF | Never leaves the user's device |
| **App info and performance** | Crash logs / Diagnostics (via Play Services / AdMob) | Yes (Free tier / Play SDK) | Yes (Google AdMob) | Analytics, Advertising, Fraud prevention | Only on free tier when consented |
| **Device or other IDs** | Anonymous `installationId` (UUID) | Yes | No | App functionality, Subscription entitlement sync | Not linked to identity |
| **Device or other IDs** | Advertising ID (AAID) | Yes (Free tier only) | Yes (Google AdMob) | Advertising | Disabled for Premium users; gated by UMP consent |
| **Financial info** | Purchase history / Play purchase token | Yes (Subscribers) | No (verified with Google Play API) | App functionality (Subscription verification) | Handled via Google Play Billing |

---

## 2. Content Rating (IARC) Questionnaire Prep
- **Category:** Utility, Productivity, Communication, or Other
- **Violence / Sexual Content / Profanity / Drugs:** **No**
- **User-to-User Interaction / Chat:** **No** (Shares files only via OS share sheet)
- **Digital Purchases:** **Yes** (`pdfhelperr_premium_monthly` subscription)
- **Web Browsing / Unrestricted Internet:** **No** (Only opens Privacy Policy / Support URLs externally)
- **Expected Rating:** Everyone / PEGI 3 / USK 0
