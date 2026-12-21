# ai.clomni:messenger (Android) changelog

## 1.0.9

- `updateUser` takes the user's email and phone too (`Clomni.updateUser(name, language, customAttributes, email, phone)`, named arguments from Kotlin;
  the Java overloads of 1.0.8 stay). They go to the user's contact in the panel; a blank
  one is ignored. The email of a user logged in by email alone (no user id) identifies them and does not change.
- `loginUser` for the user already logged in keeps the session as before, and now also sends a name, email or phone
  the server has not been told yet, in the background (`PATCH /users/me`). 1.0.8 and older kept such a change on the
  device until the next new session, so a contact stayed without the name or email the app had given. After the
  update the first login sends them once; a refused value is not sent again at every login, an offline one is.

## 1.0.8

- A news item and a FAQ answer read their text a line at a time: `## ` is a heading, `- ` a bullet, `1. ` a numbered
  item with its number as written, and `![description](https://...)` alone on its line a picture. An empty line is a
  gap. Bold, italic and links inside a line work as before; anything else is plain text.
- A picture in the text is as wide as the text and as tall as its own shape makes it (at most one and a half times its
  width), with rounded corners and a soft colour while it loads. A tap opens it full screen, and TalkBack reads its
  description. A picture that is not https is left out. The FAQ search reads only the words.
- GIFs move: in the conversation, in the full screen viewer and in the pictures of a news item's or an answer's
  text (`io.coil-kt:coil-gif`).
- With voice messages turned off in the panel (`composer.voice` false) there is no microphone; the send button and
  the paper clip stay where they are. A recording under way when it is turned off is thrown away, not sent. A voice
  message the server refuses for it says why («Səsli mesaj göndərmək bu tətbiqdə bağlıdır», `voice_disabled`) and
  offers no retry.
- The user can send where they are: «Məkanım», the last row of the attachment sheet. A sheet shows the place on a map
  with the accuracy, and «Məkanı göndər» sends it; it goes through the queue as a text does. In the conversation it is a
  map with a pin, on either side; a tap opens the phone's maps, «Kopyala» gives the coordinates. The row is there when
  the panel has it on (`composer.location`, off by default) and the app declares `ACCESS_FINE_LOCATION` and
  `ACCESS_COARSE_LOCATION` in its own manifest; the SDK's manifest declares neither. The location is read only while the
  sheet is open, with the system's `LocationManager`: no new dependency. The map picture comes from Clomni's server.
- A flow or the AI agent can ask for the location (`location_request`): under the message is «Məkanımı göndər», drawn as a
  quick reply, which opens the same sheet and sends nothing by itself. It is under the newest such message only, until
  the user has sent anything after it; not in a closed conversation, and not where «Məkanım» is missing.
- "Powered by Clomni" opens clomni.ai with the app's package name in the address (`utm_campaign`).
- A team picture that does not open is left out of Home's header and of the conversation, where it used to be an empty disc.

## 1.0.7

- A drag up or down that starts on a voice message scrolls the conversation: the waveform takes a drag only once it
  goes sideways (it took every touch before). Other bubbles already scrolled.
- The user can delete their own message while the conversation is not closed: «Sil» in the long-press menu, then
  "Mesaj silinsin?". A message not sent yet only leaves the queue. A closed conversation answers 409 and the message
  stays, with a short notice. A message deleted by the user or in the panel shows as a muted "Bu mesaj silindi" with
  its time, and nothing can be done with it; the conversation list says so too.
- With `home.tab_bar` on in the panel, Home, the conversations (with the unread count), the news and the questions
  are tabs under the list screens; a conversation, a news item or an answer opens over them, without the bar. Off,
  nothing changes.
- Home shows `home.news_on_home` news items (2 by default), and "Hamısı" when there are more; it opens the News tab
  or the news list.
- The questions (FAQ, `GET /faq`, kept like the news): Home's card with the first three ("Hamısı" when there are
  more), the list with a search on the device ("Heç nə tapılmadı" when nothing matches), and each answer on its own
  screen (`faq_opened`).
- The new texts come from `config.strings`, with az, en and ru in the SDK.
- A bot is named the same everywhere (its bubbles, the typing row, a quote of it, Home's latest message and the
  conversation list): the name the server sends with the message, else the panel's bot name, else the brand's. Its
  picture: the sender's, else the panel's bot picture, else the logo. It no longer always speaks as the brand.
- The unread badge on the conversations' tab is 16 dp high, ringed in the bar's colour and placed on the icon's top
  end, wholly inside the bar (4 dp under its top line); "99+" over 99. TalkBack reads the tab with the number
  ("Söhbətlər, 7 oxunmamış").
- How a screen opens: a new tab, or a screen pushed (the conversations, a conversation, a news item, an answer,
  "Hamısı"), shows its own background and the brand's spinner in the middle for at least 350 ms, and until its data
  is there; then it fades in over 150 ms. The screen before goes at once, and pushes slide with no fade, so two
  screens are never seen through each other. A screen gone back to is there at once. A tab keeps its state (scroll,
  search, pictures). With the system's animations off there is no fade, the spinner still comes first.
- The user can answer their own sent messages (swipe or «Cavabla»); the quote says "Siz". It already worked on
  Android and is now tested.
- With `config.conversation.single` on (the inbox keeps one conversation per user), every way to a new conversation
  ("Bizə mesaj göndərin", the list's card, `presentNewConversation`, "Yeni söhbət başlat") first asks for the list,
  under the spinner, and opens the conversation the server names in it (`resume_conversation_id`) with its history,
  instead of an empty one that jumped to it after the first message. None named, the switch off, offline, or a server
  without the field: a new conversation, as before.

## 1.0.6

A push that starts the app no longer counts as the app being open. When the app was not running, the push started it
with no screen, the SDK opened its connection and the server took the user for online: the dashboard stopped saying the
reply goes by push, and the replies after the first got no push. The connection now waits for one of the app's screens.
The same fix covers an SDK initialized late (React Native, Flutter, Unity): leaving the app now closes the connection,
so pushes come while the app is in the background. Nothing to change in the app; iOS stays 1.0.4.

## 1.0.5

The camera's FileProvider is the SDK's own class (`ai.clomni.messenger.ui.ClomniFileProvider`), so it no longer
collides with apps or libraries that declare androidx's `FileProvider` themselves, such as unity-webview: their build
stopped at the manifest merge ("provider#androidx.core.content.FileProvider@authorities … collides with another
value"). Its authority (`<applicationId>.clomni.camera`) and paths are unchanged. An app that added `tools:replace` to
get past the merge should remove it. Nothing else changes; iOS stays 1.0.4.

## 1.0.4

A flow decides whether the user can type, as its steps are set in Clomni. Buttons whose step lets the user type keep
the field under them, so an answer can be typed as well as tapped. A step that turns typing off hides the field while
the flow runs, and the lock stays after the flow is over: the bar then offers only a new conversation ("Söhbət
bağlanıb · Yeni söhbət başlat" without writing into this one). The lock (`conversation.flow.input_disabled`) is kept
in the copy on disk. With an earlier server, and with flows that do not use these settings, nothing changes: the
server sends the lock only when it is on.

## 1.0.3

The microphone answers the moment it is touched: the circle, the haptic and the clock start at once, and the hold that
records is counted from the touch, not from when the microphone is ready (on a phone that took up to two seconds, so a
short message was refused with "hold to record"). The recorder starts off the main thread.

## 1.0.2

Voice messages, as in WhatsApp: hold the microphone to record, slide left to cancel, slide up to lock, listen
before sending; voice bubbles with a filling waveform and 1×, 1.5×, 2× speed. The microphone sits to the right of the
field and turns into send once there is text; the emoji button is gone (the keyboard has emoji). Messages written
offline wait with their clock and go as soon as the network is back. Bare domains such as clomni.ai are links. The
joined line stands before the operator's first message; next to the user's own last message, the company's face. A
flow whose choice leads nowhere gives the composer back. The kept user is greeted by name on the next launch; the
messenger speaks one language online and offline; debug logs reach the system log. The attachment sheet takes a photo or a video with the camera (no permission needed unless the app declares
CAMERA). The launcher shows after a late initialize (React Native, Flutter, Unity); an app with a singleTask activity
no longer loses the open messenger; an announcement is read once by TalkBack. Recording needs the app to declare
`RECORD_AUDIO` in its own manifest (without it the microphone is not shown).

## 1.0.1

The session carries the app's package name (`app_identifier`: the `applicationId`, with any `applicationIdSuffix`), so
an inbox that names an Android package accepts its keys only from that app, as iOS already did with the bundle ID.
When the two differ, the server refuses the key and the error in the log names the package name the app sent.

## 1.0.0

The first release: the Clomni Messenger in the app's own screens (Jetpack Compose, Android 6.0+), with users and
identity verification, the flows' buttons, attachments, ratings, push replies through the app's own Firebase, the
unread count and events. The look and the texts come from the panel. Depends only on OkHttp, kotlinx.serialization,
Coil and Jetpack Compose. Distributed on Maven Central as `ai.clomni:messenger`.
