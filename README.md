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