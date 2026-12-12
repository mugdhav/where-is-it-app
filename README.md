<p align="center">
  <img src="app/src/main/res/drawable/img_app_icon_fg.png" alt="Yaad Rakho App Emblem" width="120" />
</p>

# Yaad Rakho (याद रखो)

**Apna Samaan Aasani Se Yaad Rakhein** — *A calm, voice-first Android memory companion built for elders and families.*

Yaad Rakho helps senior citizens and loved ones keep track of everyday essentials like reading glasses, house keys, medicine boxes, wallets, and kitchen jars using **one photo and their own voice** in **English, Hindi (हिंदी), or Marathi (मराठी)**.

<p align="center">
  <img src="app/src/main/res/drawable/img_empty_items.jpg" alt="Yaad Rakho Welcome Illustration" width="480" />
</p>

---

## Download Beta APK & Watch Demo

### 1. Download Beta Test APK (`v1.0.0-beta.1`)
- **[Download Beta APK ZIP (`v1.0.0-beta.1`)]([https://github.com/YOUR-USERNAME/YOUR-REPO/releases/tag/v1.0.0-beta.1])** *(replace `YOUR-USERNAME/YOUR-REPO` with this repository's GitHub path — available under GitHub **Releases → `v1.0.0-beta.1`**)*.
- Unzip the downloaded file on your Android phone (Android 7.0 / API 24+) and tap the `.apk` to install.
- *Beta note:* While in closed testing, your Google email must be included in the project's approved test users to sign in.

### 2. Mobile-Screen App Demo (YouTube)
Tap the phone preview below to watch the mobile-screen demo showing the full journey from tapping the app icon to saving and finding an item:

<p align="center">
  <a href="https://go.vmugdha.in/gRn" title="Watch Yaad Rakho Mobile Screen Demo on YouTube">
    <img src="docs/images/demo_mobile_preview.jpg" alt="Watch Yaad Rakho Mobile Screen Demo on YouTube" width="280" />
  </a>
</p>

<p align="center">
  ▶ <a href="https://go.vmugdha.in/gRn"><strong>Watch App Demo on YouTube (Mobile Screen Size)</strong></a>
</p>

### 3. Alternative Visual Guides (No Video Needed)
- **Interactive Slide Deck (English • हिंदी • मराठी):** [Browse the Visual Guide Deck (`docs/GUIDE_DECK.md`)](docs/GUIDE_DECK.md) right on GitHub.
- **Printable PDF User Guide:** [Download `YaadRakho_User_Guide.pdf` (`docs/YaadRakho_User_Guide.pdf`)](docs/YaadRakho_User_Guide.pdf) to view offline, share on WhatsApp, or print for family elders *(the app also exports localized PDFs inside **Guide → Export PDF**)*.

---

## Why Yaad Rakho?

- **Designed for Senior Eyes & Hands:** Warm off-white background (`#FAF7F0`), high-contrast dark charcoal typography (`22sp+` body text, `30sp+` headings), oversized `72dp+` buttons, generous spacing, and gentle tap haptics.
- **Trilingual by Default:** Speak or search naturally in **English**, **हिंदी**, or **मराठी** — even mix languages. Save *"Pickle jar in top kitchen shelf"* in English and ask *"अचार की बरनी कहाँ है?"* or *"lonchyachi barni"* later.
- **Hear Your Own Voice Back:** When an item is found, Yaad Rakho shows the full-width photo, large location text, and automatically plays back your original voice note.
- **Built-in Voice Guide + PDF Export:** First-time users get an interactive 4-slide walkthrough with spoken narration in English, Hindi, or Marathi, plus a one-tap **PDF** export button inside the guide.
- **Forgiving Controls:** Every long-running recording, AI analysis, or search screen includes a clear **Clear & Try Again** option so users never feel stuck.

---

## How the App Works

### 1. Save an Item — **Save Item (समान रखें)**

<p align="center">
  <img src="app/src/main/res/drawable/img_slide_save.jpg" alt="Save Item with Photo and Voice" width="460" />
</p>

1. Tap the large green **Save Item (समान रखें)** button on the home screen.
2. Point the camera at the item (e.g., keys, spectacles, medicine strip) and tap **Take Photo (फोटो लें)**.
3. Immediately after the photo is captured, speak naturally where you placed it — for example: *"My reading glasses are on the dining table"* or *"चाबी अलमारी में है"*.
4. Tap **Done Speaking (हो गया)**. Yaad Rakho indexes the photo and voice clue across English, Hindi, and Marathi, checks whether the same item was already saved earlier (offering **Update Existing Location** if you moved it), and saves it safely to your account.

---

### 2. Find an Item — **Find Item (समान ढूंढें)**

<p align="center">
  <img src="app/src/main/res/drawable/img_slide_find.jpg" alt="Find Item by Speaking in Any Language" width="460" />
</p>

1. Tap the large blue **Find Item (समान ढूंढें)** button.
2. Ask out loud in English, Hindi, or Marathi (or type into the search box if preferred).
3. Yaad Rakho matches across item names, trilingual synonyms, visual appearance, and location notes — even across languages.
4. When matched, the **Found Item (मिल गया)** screen opens with the large photo, clear location card, and automatic voice-note playback (with a **Replay Voice** button).

---

### 3. View Everything — **All Saved Items (सब देखें)**

<p align="center">
  <img src="app/src/main/res/drawable/img_slide_browse.jpg" alt="Browse All Saved Items Grid" width="460" />
</p>

- Browse all active saved items in a clean **2-column photo grid** with large labels.
- Tap any card to view its full photo, location, and voice recording.
- Archive items you no longer need (and restore them anytime from the **Archived** tab) or permanently delete them.

---

### 4. Interactive Voice Guide & Offline Safety

- Tap **Guide (मदद)** in the top-right corner of the home screen to open the 4-slide interactive tutorial with spoken audio in **English**, **हिंदी**, or **मराठी**.
- Saved items are cached locally on the device via Cloud Firestore offline persistence, so items remain viewable even on patchy home Wi-Fi.

---

## Privacy & Data Safety

- Each user signs in with their own Google account; saved items live strictly under `users/{userId}/items` and are protected by Firebase Authentication, App Check, Cloud Firestore Security Rules (`firestore.rules`), and Firebase Storage rules (`storage.rules`) using authenticated SDK access (no public tokenized download URLs).
- No API keys or private credentials are stored in this repository.

---

## Want to Make This App Better for Your Elders & Dear Ones?

Contributions, accessibility improvements, regional language refinements, and bug fixes are warmly welcome!

👉 **Read the [Developer & Contributor Guide (CONTRIBUTING.md)](CONTRIBUTING.md)** for architecture details, Firebase setup with your own project (without secrets or API keys), accessibility guidelines, and build/test commands.

---

## License

Copyright © 2026 Mugdha Vairagade.

This project is licensed under the **[Apache License, Version 2.0](LICENSE)** — see the [LICENSE](LICENSE) and [NOTICE](NOTICE) files for details.

