# Ratesync

Android TV app to automatically switch display refresh rate to match content frame rate for smoother video playback

## Local development

To run this app locally:
1. You need an NVIDIA Shield TV to run it on since it won't run on an emulator
1. Make sure your Shield is on the same network as your development machine
1. In your Shield's developer settings screen, turn on Network Debugging
1. Note down your Shield's IP address
1. On your development machine, run `adb connect x.x.x.x` where `x.x.x.x` is your Shield's IP address

After doing the above, you can build and install the app on your Shield just like normal

## Persistent data

Ratesync stores persistent data in a few different places:
|  Name  | Location | Data | Reason |
| ------ | -------- | ------- | ------ |
| Application settings | `app.xml` | User preferences | Standard practice |
| Service settings | `service.xml` | Persistent service state and cached copies of user preferences | Service might need to save data across process or device restarts, and Android [`SharedPreferences`](https://developer.android.com/reference/android/content/SharedPreferences) is not safe to share between processes |
| ADB keys | [Android keystore](https://developer.android.com/training/articles/keystore) | RSA key-pair | To authenticate against the device's ADB server without storing the private key in plain-text |
