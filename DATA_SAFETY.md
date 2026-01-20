# Data Safety Form - Play Console Responses

Use this document to fill out the Data Safety section in Google Play Console.

---

## Data Collection Overview

### Does your app collect or share any user data?
**Yes**

---

## Data Types Collected

### 1. Device or other identifiers
- **Collected**: Yes (via AdMob)
- **Shared**: Yes (with Google for advertising)
- **Purpose**: Advertising
- **Is data encrypted in transit?**: Yes
- **Can users request data deletion?**: Yes (by uninstalling app)
- **Is data required or optional?**: Required for free version (ads), optional for paid

### 2. App activity - App interactions
- **Collected**: No
- **Shared**: No
- **Purpose**: N/A

### 3. Crash logs
- **Collected**: No
- **Shared**: No
- **Purpose**: N/A

---

## Data NOT Collected

| Data Type | Collected? |
|-----------|------------|
| Photos and videos | ❌ NO (processed locally only) |
| Location | ❌ NO |
| Personal info (name, email) | ❌ NO |
| Financial info | ❌ NO |
| Contacts | ❌ NO |
| Messages | ❌ NO |
| Audio | ❌ NO |
| Files and docs | ❌ NO (PDFs stored locally only) |
| Calendar | ❌ NO |
| Health info | ❌ NO |

---

## Key Points to Emphasize

> **Your images and PDFs are NEVER uploaded to any server.**
> All image processing and PDF creation happens entirely on your device.

---

## Security Practices

- [ ] Data is encrypted in transit (HTTPS/TLS)
- [ ] App follows Google Play's Families Policy: **N/A** (not a kids app)
- [ ] Users can request data deletion: **Yes** (uninstall clears all local data)

---

## Recommended Privacy Policy URL

Host your `PRIVACY_POLICY.md` on one of these:
1. GitHub Pages: `https://yourusername.github.io/image2pdf/privacy`
2. Google Sites (free)
3. Your own domain

**Required format**: Must be HTTPS

---

## Play Store Description Privacy Statement

Add this to your app description:

```
🔒 PRIVACY FIRST
• All processing happens on your device
• Your images and PDFs are never uploaded
• No account or login required
• No personal data collected

Permissions explained:
• Camera: To photograph documents
• Storage: To save PDFs and access gallery images
```

---

## Ads Disclosure

Add to description:

```
This app contains ads. Premium users enjoy ad-free experience.
```
