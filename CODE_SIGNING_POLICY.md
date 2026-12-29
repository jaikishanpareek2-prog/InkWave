# Code signing policy

Status: code signing is planned and **not active yet**. The Windows app is currently published unsigned. This policy describes how signing will work once the SignPath Foundation approves the project; until then no file is signed with a SignPath certificate.

Planned free code signing for the InkWave Windows app: [SignPath.io](https://signpath.io), certificate by [SignPath Foundation](https://signpath.org).

## What will be signed

Only the Windows files that InkWave builds itself: the installer (`InkWave-*.msi`) and the programs inside the portable zip. Android files are not signed with this certificate.

## How a file gets signed

- Every signed file will be built from this public repository (`jaikishanpareek2-prog/InkWave`) by GitHub Actions (workflow `InkWave for Windows`). Nobody uploads a file by hand.
- The product name (InkWave) and the version are set in the build and checked by the signing policy.
- Every release is approved by hand before it is signed.
- The private key stays with SignPath. It is never on a developer computer.

## Roles

| Role | Who |
| --- | --- |
| Author, reviewer, approver | [@jaikishanpareek2-prog](https://github.com/jaikishanpareek2-prog) |

All people with these roles use multi factor authentication on GitHub and SignPath.

## Privacy

The Windows app does not send information to any other computer unless the person asks for it by using a feature that needs the internet: saving a web page as PDF (loads the page the person typed), translating a document (sends the text only to the translation server the person entered), Nextcloud or WebDAV (talks only to the server the person entered), and downloading extra scan languages (from the official Tesseract files on GitHub). There is no tracking, no account and no automatic update check. Third party parts and their licences are listed in `docs/DEPENDENCIES.md`.

## Uninstall

The installer adds InkWave to Windows "Installed apps". It can be removed there. The portable zip is removed by deleting its folder. Downloaded scan languages are in `.inkwave` in the user folder and can be deleted.
