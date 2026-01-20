# Pre-Launch Checklist

Use this checklist before submitting to Play Store.

---

## 🔐 Security & Compliance

- [ ] Privacy Policy hosted on public HTTPS URL
- [ ] Data Safety form completed in Play Console
- [ ] App description states:
  - [ ] Offline processing
  - [ ] No image upload to servers
  - [ ] Permissions rationale

---

## 🧪 Testing (Critical)

- [ ] Test on 1GB RAM physical device
- [ ] Test 20-image PDF export
- [ ] Test orientation change during export
- [ ] Kill app during export → reopen → no crash
- [ ] Test rewarded ad failure (no internet)
- [ ] Test purchase flow end-to-end
- [ ] Test restore purchase after reinstall

---

## 💰 Monetization Verification

- [ ] In-app product ID matches Play Console
- [ ] Purchase restore works after reinstall
- [ ] Watermark logic cannot be bypassed
- [ ] Ads disabled after purchase
- [ ] Rewarded ad clearly marked "optional"

---

## 📸 Store Assets

### Screenshots (Show in order)
1. **Capture** - Camera with document detected
2. **Auto-crop** - Document with corner handles
3. **Filters** - Filter selection screen
4. **Export** - Quality selection
5. **Success** - Share/Open options

### Feature Graphic Text
```
Scan Images → PDF in Seconds (Offline)
```

### Short Description (80 chars)
```
Convert photos to PDF offline. Auto-crop, filters, no watermark (premium).
```

### Full Description Must Include
- [ ] Offline processing
- [ ] No login required
- [ ] Permission explanations
- [ ] Ads disclosure
- [ ] Premium features

---

## 🔧 Build Configuration

- [ ] `google-services.json` added
- [ ] Test AdMob IDs replaced with production
- [ ] Release keystore created and secured
- [ ] Signing config in build.gradle.kts
- [ ] ProGuard rules tested
- [ ] Version code incremented

---

## 🚀 Release Strategy

1. **Internal Testing** (5 testers) - 2 days
2. **Closed Testing** (20+ testers) - 5 days
3. **Open Testing** (optional)
4. **Production Rollout**:
   - Day 1: 5%
   - Day 3: 20%
   - Day 7: 50%
   - Day 10: 100%

---

## ✅ Final Verification

- [ ] No ANRs in Play Console
- [ ] No crashes in Crashlytics
- [ ] Rating above 4.0 in testing
- [ ] All localized strings reviewed
- [ ] App size under 15MB (target)

---

## Contact Points

- Support email: gamearcade199@gmail.com
- Privacy email: gamearcade199@gmail.com
