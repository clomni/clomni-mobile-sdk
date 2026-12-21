# Changelog

## 1.0.9

The native SDKs are 1.0.9 on both platforms. `Clomni.UpdateUser(name, language, customAttributes, email, phone)` takes `email` and `phone` too; they go to the user's contact in
the panel, and a blank one is ignored. `loginUser` for the user already logged in now also sends a name, email or
phone the panel does not have yet (before, they stayed on the device until the next new session); after the update
the first login sends them once. Nothing else changes.

## 1.0.8

The native SDKs are 1.0.8 on both platforms. News and FAQ answers show headings, lists and pictures written in the
panel; GIFs move in the conversation and in the pictures of news and answers; the panel can turn voice messages off
for the app's users, and then there is no microphone. The wrapper's API does not change.

The user can send where they are ("My location" in the attachment sheet), checked on a map before it goes. It is off
until the panel turns it on, and the app declares the permission: `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION` in
the Android manifest, `NSLocationWhenInUseUsageDescription` in `Info.plist` (*Player Settings → iOS → Location Usage Description*).

A flow or the AI agent can ask for it: the message has a "Send my location" button under it that opens the same map. There
is nothing to call.

**Add the iOS text when you update, with the option on or off**: the iOS SDK 1.0.8 links CoreLocation, and App Store
Connect may send a warning about a build without it.

## 1.0.7

The native SDKs are 1.0.7 on both platforms. The user deletes their own message while the conversation is open;
a bottom tab bar (Home, Chats, News, FAQ), a FAQ with search and the number of news on Home come from the panel; a drag
that starts on a message scrolls the conversation on iOS 18 and from a voice message on Android; on iOS a second quick
tap on Send no longer sends a message twice. Nothing changes in the wrapper's API.

## 1.0.6

Android: a push that starts the app no longer counts as the app being open, so the replies after the first still come
as pushes, and leaving the app closes the connection when the SDK was initialized late. The Android SDK is 1.0.6; iOS
is unchanged and stays 1.0.4.

## 1.0.5

Android: the camera's FileProvider is the SDK's own class, so it no longer collides with apps or libraries (e.g.
unity-webview) that declare androidx FileProvider: a game with unity-webview builds for Android again, with no
`tools:replace`. The Android SDK is 1.0.5; iOS is unchanged and stays 1.0.4.

## 1.0.4

The native SDKs 1.0.4: a flow decides whether the user can type. Buttons can keep the field under them, and a step
that turns typing off keeps the conversation locked after the flow is over, offering only a new conversation. With an
earlier server, and with flows that do not use these settings, nothing changes.

## 1.0.3

The native SDKs 1.0.3: the microphone answers the moment it is touched, and a press of about a second records instead
of asking to hold.

## 1.0.2

The native SDKs 1.0.2 on both platforms: voice messages (the microphone replaces the emoji button), the camera,
offline messages that wait and go when the network is back, the launcher after a late initialize, and the fixes the
first integration tests found. Recording needs `RECORD_AUDIO` in the Android manifest and `NSMicrophoneUsageDescription`
in the iOS Info.plist; without them the microphone is not shown.

## 1.0.1

Android: the session carries the app's package name (Android SDK 1.0.1), so an inbox that names an Android
package accepts its keys only from that app, as iOS already did with the bundle ID.

## 1.0.0

The first release: the Clomni Messenger in Unity on Android and iOS through the native SDKs, with the same calls as
the React Native and Flutter packages and their events as C# events. Native dependencies through EDM4U; samples for
the basic calls and for Firebase push.
