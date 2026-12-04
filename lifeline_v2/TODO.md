- [ ] Inspect current UI/templates and controller endpoints for triage admit, triage search, and surgeon patient search
- [ ] Update triage admit form to remove “TARGET ADMISSION HOSPITAL” and stop accepting hospital selection from triage workers


- [ ] Update NavigationController.processAdmission to derive hospitalId from logged-in user (from users.hospital_id)
- [ ] Add SURGEON-authorized patient search endpoint used by surgeon page (fix 403)

- [ ] Update surgeon.html JS to call the new endpoint and ensure only the desired forms are shown by default
- [ ] Update SecurityConfig to allow the new endpoint for SURGEON
- [ ] Restart app and verify:
  - [ ] triage page renders without hospital dropdown
  - [ ] /admit-patient works without hospitalId param
  - [ ] surgeon patient search works (no 403)

