# Versions

## 1.0.9

| Package | Version |
|---|---|
| Android `ai.clomni:messenger` | 1.0.9 |
| iOS `ClomniMessenger` | 1.0.9 |
| React Native `@clomni/react-native` | 1.0.9 |
| Flutter `clomni_flutter` | 1.0.9 |
| Unity | tag `unity-1.0.9` |

The same on every platform:
- `updateUser` takes the user's email and phone too: `email`, `phone`. They go to the user's contact in Clomni. A blank
  one clears nothing. The email of a user known by their email (no `userId`) does not change.
- When `loginUser` is called again for the same user, the session stays the same, but a name, email or phone Clomni
  does not have yet goes to the server at once. In 1.0.8 and older they stayed on the device and reached the panel
  only after the user logged out and in again. At the first login after the update the SDK sends them once, so the
  contacts of existing users are completed too.

Nothing has to change in the code. To update, set the version to 1.0.9: Android `ai.clomni:messenger:1.0.9`, iOS
1.0.9, React Native `@clomni/react-native@1.0.9`, Flutter `clomni_flutter: ^1.0.9`, Unity `#unity-1.0.9`. Call
`updateUser(name, email)` when the profile is filled in or changes, and give `loginUser` the name and email when the
app starts: [Changing the user's details](02-identity.md).

## 1.0.8

| Package | Version |
|---|---|
| Android `ai.clomni:messenger` | 1.0.8 |
| iOS `ClomniMessenger` | 1.0.8 |
| React Native `@clomni/react-native` | 1.0.8 |
| Flutter `clomni_flutter` | 1.0.8 |
| Unity | tag `unity-1.0.8` |

The same on every platform:
- News and FAQ answers can have headings, bullet and numbered lists and pictures, written in the panel's editor. A
  picture is as wide as the text, a tap opens it full screen, and screen readers read its description.
- GIFs move: in the conversation, in the full screen viewer and in the pictures of news and FAQ answers.
- Voice messages can be turned off for the app's users with the **Voice messages** switch in the channel's settings.
  Then there is no microphone in the app; your team can still send voice messages.
- Users can send where they are: "My location" in the attachment menu, checked on a map before it goes. The conversation
  shows the map, and a tap opens the phone's maps. It is off by default; the **Sending a location** switch in the v2
  panel turns it on. The app has to declare the location permission: [Android](03-android.md#requirements),
  [iOS](04-ios.md#infoplist).
- A flow and the AI agent can ask for the location: the message has a "Send my location" button under it.

**When you update an iOS app, add the `NSLocationWhenInUseUsageDescription` text to `Info.plist`**, even if you do not
turn on sending a location: [iOS → Info.plist](04-ios.md#infoplist).

Nothing else changes in the code; the new features come from the panel. To update, set the version to 1.0.8: Android
`ai.clomni:messenger:1.0.8`, iOS 1.0.8, React Native `@clomni/react-native@1.0.8`, Flutter `clomni_flutter: ^1.0.8`,
Unity `#unity-1.0.8` (then resolve with EDM4U). An app on 1.0.7 or older still shows the news and the answers, with a
link in place of each picture and bold text in place of each heading. With voice messages off, such an app still shows
the microphone, but the server refuses the voice message.

## 1.0.7

| Package | Version |
|---|---|
| Android `ai.clomni:messenger` | 1.0.7 |
| iOS `ClomniMessenger` | 1.0.7 |
| React Native `@clomni/react-native` | 1.0.7 |
| Flutter `clomni_flutter` | 1.0.7 |
| Unity | tag `unity-1.0.7` |

The same on every platform:
- The user deletes their own message while the conversation is open: press and hold it, then **Delete**. A closed
  conversation's messages cannot be deleted. A deleted message shows as "This message was deleted" on both sides. In the
  panel, operators can delete a message and reply to one (quote it) too.
- A bottom tab bar: Home, Chats (with the unread count), News, FAQ. Switched on in the panel under Appearance › Home.
- FAQ: the questions and answers written in the panel's FAQ section, with search. Home can show the first three as a
  card.
- Home shows as many news items as the panel chooses (1-3, two by default); the rest are in News.
- On iOS 18 a drag that started on a message did not scroll the conversation; now it does, on a voice message too
  (also on Android). On iOS, tapping Send twice quickly no longer sends the message twice.

No code changes; the new features are switched on in the panel. To update, set the version to 1.0.7: Android
`ai.clomni:messenger:1.0.7`, iOS 1.0.7, React Native `@clomni/react-native@1.0.7`, Flutter `clomni_flutter: ^1.0.7`,
Unity `#unity-1.0.7` (then resolve with EDM4U).

## 1.0.6

| Package | Version |
|---|---|
| Android `ai.clomni:messenger` | 1.0.6 |
| React Native `@clomni/react-native` | 1.0.6 |
| Flutter `clomni_flutter` | 1.0.6 |
| Unity | tag `unity-1.0.6` |
| iOS `ClomniMessenger` | 1.0.4, unchanged |

Only Android changes. A push that arrives while the app is not running starts it with no screen. The SDK took that
for the app being open and connected, and the server saw the user online: the dashboard no longer said the reply goes
by push, and the replies after the first got no push. The connection now waits for one of the app's screens. In apps
that initialize the SDK late (React Native, Flutter, Unity), leaving the app now closes the connection too, so pushes
arrive in the background. Nothing changes in your code.

To update: Android `ai.clomni:messenger:1.0.6`, React Native `@clomni/react-native@1.0.6`, Flutter
`clomni_flutter: ^1.0.6`, Unity `#unity-1.0.6` (then resolve with EDM4U). iOS stays at 1.0.4.

## 1.0.5

| Package | Version |
|---|---|
| Android `ai.clomni:messenger` | 1.0.5 |
| React Native `@clomni/react-native` | 1.0.5 |
| Flutter `clomni_flutter` | 1.0.5 |
| Unity | tag `unity-1.0.5` |
| iOS `ClomniMessenger` | 1.0.4, unchanged |

Only Android changes. The SDK's camera now uses its own FileProvider class. Before, an Android build could stop at the
manifest merge when the app or another library (for example unity-webview in a Unity game) also used androidx's
FileProvider: `provider#androidx.core.content.FileProvider@authorities … collides with another value`. 1.0.5 builds
next to them. If you added `tools:replace` to get past that error, remove it. Nothing else changes.

To update: Android `ai.clomni:messenger:1.0.5`, React Native `@clomni/react-native@1.0.5`, Flutter
`clomni_flutter: ^1.0.5`, Unity `#unity-1.0.5` (then resolve with EDM4U). iOS stays at 1.0.4.

## 1.0.4

All packages are 1.0.4: Android, iOS, React Native, Flutter and Unity (tag `unity-1.0.4`).

- When "Customer can't type" is off on a buttons step, the text box stays under the buttons. The customer can pick a
  button or type the answer.
- After a "Turn off typing" step the customer can't write in this conversation. The lock stays after the flow is
  over: if the conversation is closed, the customer can only start a new one. Typing comes back at a question step, on
  handover to an agent, or when an agent writes.
- Flows that don't use these settings work as before. Earlier SDK versions don't see these settings and behave as
  before.

To update, set the version to 1.0.4: Android `ai.clomni:messenger:1.0.4`, React Native `@clomni/react-native@1.0.4`,
Flutter `clomni_flutter: ^1.0.4`, Unity `#unity-1.0.4`, iOS `from: "1.0.4"` or `:tag => '1.0.4'`.

## 1.0.3

All packages are 1.0.3: Android, iOS, React Native, Flutter and Unity (tag `unity-1.0.3`).

- The microphone button answers the moment it is touched: the circle, the timer and the vibration come at once.
- A one-second press is recorded too, and the "press and hold" hint no longer shows.

To update, set the version to 1.0.3: Android `ai.clomni:messenger:1.0.3`, React Native `@clomni/react-native@1.0.3`,
Flutter `clomni_flutter: ^1.0.3`, Unity `#unity-1.0.3`, iOS `from: "1.0.3"` or `:tag => '1.0.3'`.

## 1.0.2

| Package | Version |
|---|---|
| Android `ai.clomni:messenger` | 1.0.2 |
| React Native `@clomni/react-native` | 1.0.2 |
| Flutter `clomni_flutter` | 1.0.2 |
| Unity | tag `unity-1.0.2` |
| iOS `ClomniMessenger` | 1.0.2 |

### What changed

- Voice messages: press and hold the microphone button. Slide left to cancel, slide up to lock. You can listen before
  sending, at 1×, 1.5× or 2×.
- Photos and videos from the camera.
- Messages written offline wait in a queue and go out when the connection is back.
- Bare addresses such as `clomni.ai` become links.
- The floating button shows even when `initialize` is called late (React Native, Flutter, Unity).
- Android: the Messenger no longer disappears in an app whose `MainActivity` is `singleTask`.
- The user's name is kept when the app opens again.
- The "joined the conversation" line is in its right place.
- The company's logo next to "You".
- A flow ends at a choice that leads nowhere, and the text field opens.
- On iPhone the text field stays on top of the keyboard.
- The `debug` level writes the SDK's steps to the log.
- The Messenger's language is the same online and offline.
- The emoji button is gone; the microphone button is on the right of the text field.

### Permissions

- Android: voice messages need `RECORD_AUDIO` declared in the app's manifest, otherwise the microphone button does not
  show. The camera needs no permission. See [Android → Requirements](03-android.md#requirements).
- iOS: `NSCameraUsageDescription` and `NSMicrophoneUsageDescription`. See [iOS → Info.plist](04-ios.md#infoplist).

### How to update

- **Android:** `implementation("ai.clomni:messenger:1.0.2")`.
- **React Native:** `npm install @clomni/react-native@1.0.2`, then build the app again (`pod install` on iOS).
- **Flutter:** `clomni_flutter: ^1.0.2`, then `flutter pub get`.
- **Unity:** the package URL `https://github.com/clomni/clomni-mobile-sdk.git?path=unity#unity-1.0.2`, then **Force
  Resolve**.
- **iOS:** `from: "1.0.2"` in Swift Package Manager, `:tag => '1.0.2'` in CocoaPods. This time the iOS code changed too.

## 1.0.1

| Package | Version |
|---|---|
| Android `ai.clomni:messenger` | 1.0.1 |
| React Native `@clomni/react-native` | 1.0.1 |
| Flutter `clomni_flutter` | 1.0.1 |
| Unity | tag `unity-1.0.1` |
| iOS `ClomniMessenger` | 1.0.0, unchanged |

### What changed

The Android SDK sends the app's package name when it connects. Clomni compares it with the inbox's "Android package
name" and refuses the key when they differ. iOS has done the same with the Bundle ID from the start. React Native,
Flutter and Unity 1.0.1 use the new Android SDK. Nothing changed on iOS.

### Who it affects

Apps on Android. If the inbox's Android package name is the app's `applicationId`, nothing changes. If it is not,
the Android app no longer connects after 1.0.1. An inbox without an Android package name has no check.

`applicationIdSuffix` is part of the package name. A debug build with a `.debug` suffix is
`com.example.app.debug` and is refused by an inbox that says `com.example.app`. Test with a build without the
suffix, or make a separate inbox for the debug app.

### Before you update

The inbox's Android package name must be the `applicationId` in `app/build.gradle(.kts)`. It is entered in the
wizard when the inbox is created, and the panel has no place to change it later. If it is wrong, write the app's
correct package name to Clomni AI and the Clomni team will fix it.

### How to update

- **Android:** `implementation("ai.clomni:messenger:1.0.1")`, then Gradle sync.
- **React Native:** `npm install @clomni/react-native@1.0.1`, then build the app again.
- **Flutter:** `clomni_flutter: ^1.0.1` in `pubspec.yaml`, then `flutter pub get`.
- **Unity:** change the package's URL in Package Manager to
  `https://github.com/clomni/clomni-mobile-sdk.git?path=unity#unity-1.0.1` (or `#unity-1.0.1` in
  `Packages/manifest.json`), then **Assets → External Dependency Manager → Android Resolver → Force Resolve**.
- **iOS:** nothing to do.

### When they differ

The Messenger does not open; the server refuses the key with 401 `invalid_api_key`. In Logcat, tag `Clomni`
(the SDK writes this message in Azerbaijani):

```text
api_key səhvdir və ya bu platforma üçün deyil. Tətbiqin paket adı: com.example.app.debug; paneldəki Android paket adı ilə eyni olmalıdır (applicationIdSuffix da sayılır)
```

Compare the package name in the log with the one in the panel.

## 1.0.0

The first release: Android, iOS, React Native, Flutter and Unity.
