# InkWave for Windows (this branch)

This branch is only for the Windows app. The Android app lives on `main` and is never changed from here.

Rules
- Windows app code goes only in `windows/` on this branch. Nothing Windows specific goes to `main`.
- The shared logic is the `core/` module (pure Kotlin, no Android). Fixes to it are made on `main` and brought here with `git merge main`.
- Android builds and releases come only from `main`.

Status: empty start. The core tests already run on Windows (see `.github/workflows/core.yml` on main).
