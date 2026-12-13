# Shelf Check

**Find what you own, remember where you put it, and keep track of what to buy.**

Shelf Check is an offline-first Android app for household inventory and shopping. Organize your things by room, cupboard, box, or folder. Print a QR label for a box, stick it on the outside, and scan it in the app to see what is inside.

![Shelf Check workflow: organize items, print a QR label, and scan to view contents](docs/images/shelf-check.svg)

## What you can do

- **Organize inventory.** Create nested storage locations, search for items, track quantities, and see where items were moved.
- **Label your storage.** Save printable QR labels for locations and items. Scanning a location label shows its contents, including items in nested locations.
- **Plan your shopping.** Add items manually or scan product barcodes. Organize the list by category and shop, track estimated costs, and put purchased items away in your inventory.
- **Keep details together.** Attach photos or receipts and set expiry reminders.
- **Back up your data.** Export a backup to your phone or save a copy to Google Drive. Restore from a backup file when needed.

## Build and run

Shelf Check supports **Android 8.0 (API 26) or newer**. To build it, install Android SDK Platform 36 and select Android Studio’s bundled Gradle JDK.

1. Clone this repository.
2. Open the **android** directory in Android Studio and let Gradle sync.
3. Select a device or emulator and run the **app** configuration.

The repository includes the bundled web interface used by the Android app. After editing the interface or its Android integration scripts, regenerate the assets from the repository root with `python android/tools/build_assets.py`.

The quickest way to check inventory, shopping, and navigation logic is `node prototype/verify-prototype.cjs`.

## How it works

The Android app uses Java for device features and a local WebView for the interface. Inventory is stored on the device. QR and barcode decoding uses [ZXing](https://github.com/zxing/zxing). Google Drive backup is a manual export through Android's file picker or the Drive app.

- [Android app](android/app/src/main)
- [Interface source and tests](prototype)
- [Build and interface integration scripts](android/tools)

## License

[MIT](LICENSE)
