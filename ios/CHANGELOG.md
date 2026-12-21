# ClomniMessenger for iOS — changelog

## 1.0.9

- `updateUser` takes the user's email and phone too (`Clomni.updateUser(name:email:phone:language:customAttributes:)`, every one optional, so
  existing calls compile as they are). They go to the user's contact in the panel; a blank
  one is ignored. The email of a user logged in by email alone (no user id) identifies them and does not change.
- `loginUser` for the user already logged in keeps the session as before, and now also sends a name, email or phone
  the server has not been told yet, in the background (`PATCH /users/me`). 1.0.8 and older kept such a change on the
  device until the next new session, so a contact stayed without the name or email the app had given. After the
  update the first login sends them once; a refused value is not sent again at every login, an offline one is.

## 1.0.8

A news item and a FAQ answer read their text a line at a time: `## ` is a heading, `- ` a bullet, `1. ` a numbered
item with its number as written, and `![description](https://...)` alone on its line a picture. An empty line is a gap.
Bold, italic and links inside a line work as before; anything else is plain text. A picture in the text is as wide as
the text and as tall as its own shape makes it (at most one and a half times its width), with rounded corners and a soft
colour while it loads. A tap opens it full screen, and VoiceOver reads its description. A picture that is not https is
left out. The FAQ search reads only the words.

GIFs move: in the conversation, in the full screen viewer and in the pictures of a news item's or an answer's text.
They are read with ImageIO and played by a `UIImageView`; the image cache keeps them as before, and now counts every
frame against its memory.

With voice messages turned off in the panel (`composer.voice` false) there is no microphone; the send button and the
paper clip stay where they are. A recording under way when it is turned off is thrown away, not sent. A voice message
the server refuses for it says why («Səsli mesaj göndərmək bu tətbiqdə bağlıdır», `voice_disabled`) and offers no retry.

The user can send where they are. With it turned on in the panel (`composer.location`, off by default) and
`NSLocationWhenInUseUsageDescription` in the app's Info.plist, the attachment sheet ends with «Məkanım»: iOS asks for the
permission while the app is used, then a sheet shows the place on a map with how sure the phone is, and «Məkanı göndər»
sends it. The best position of 15 seconds at most; worse than 100 m it is said to be approximate and can be looked for
again. Nothing is read before the tap, and nothing after the sheet is closed; the SDK never asks for the location in the
background. Without the Info.plist text there is no such row and the log says what is missing. The map picture comes from
Clomni's server, so nobody else is told where the user is. In the conversation a location, the user's or one an agent
sends, is a map with a pin; a tap opens it in Apple Maps, and copying it gives the coordinates. The privacy manifest now
lists the precise location: linked to the user, for the app's functionality, not for tracking.

A flow or the AI agent can ask for the location (`location_request`). Under the message is «Məkanımı göndər», drawn as a
quick reply with a pin: a tap opens the same sheet and sends nothing by itself. It is under the newest such message only,
until the user has sent anything after it; not in a closed conversation, and not where «Məkanım» is missing.

At New Year, while it is on in Clomni, Home has a garland under the status bar and snow behind the greeting, drawn in
code. It moves only while Home is on the screen, and with Reduce Motion it stands still. Without it nothing changes.

«Powered by Clomni» opens clomni.ai with the app's bundle id in the address (`utm_campaign`); nothing about the user.

Each news item is a card of its own, on Home and in the news list, 12 pt apart, with «Hamısı» under them on Home, as on
Android. All of them used to be in one card with nothing between them, and two items read as one.

The team's faces in Home's header stand beside ✕ again: they were in the middle of the bar. A team picture that does not
open is left out, where it used to be an empty disc, in the header and in the conversation.

## 1.0.7

Send empties the field on the tap, as on Android, and puts the text (or the picked file) back if it could not go. It
used to empty only when the send returned, which for a new conversation's first message is after the server has created
the conversation; a second tap in that time sent the message twice.

A drag that starts on a message bubble scrolls the conversation again (iOS 18 and later). The swipe to answer and the
voice message's waveform now use a pan that starts only sideways, so a drag up or down from a bubble or a waveform is
the list's; a drag to the right still answers, and a drag along the waveform still moves the playhead.

The user can delete their own message while the conversation is not closed: "Sil" in the long-press menu, after a
question. It goes for everyone and shows as "Bu mesaj silindi" in a muted bubble, its time kept; a message not sent
yet only leaves the queue. If the conversation was closed meanwhile, the message stays and the app says so. A message
an operator deletes in Clomni shows the same, and a quote of a deleted message reads "Mesaj silinib". A deleted
message has no menu.

With `home.tab_bar` on in Clomni, tabs under the list screens: Home, the conversations with the unread count, the
news while there is some, the FAQ while it is on and has a question; a conversation, a news item and an answer hide
them. Without it nothing changes. Home's news card shows `home.news_on_home` items (two by default) and "Hamısı" when
there are more, to the news tab or the news list. The FAQ: Home's card with the first three questions, the list with
a search on the device, each answer on the news item's screen; opening one is reported as `faq_opened`.

A bot (a flow, Clomni AI, an AgentBot) shows by the name and picture the server sends with its message, else the
bot's name and picture from Clomni's appearance settings, else the brand's name and logo. 1.0.6 put the brand over
every bot message. The same in the conversation, in quotes, while it types, on Home's last message and in the
conversations' list. Operators and the user show as before.

The unread count on the conversations' tab is 16 pt high, ringed in the bar's colour, at the icon's top right corner,
and stands wholly inside the tab bar, 6 pt under its top line; "99+" over 99. VoiceOver reads the tab with the count
("Söhbətlər, 7 oxunmamış").

A screen coming into view, a tab or a pushed one (the conversations, a conversation, a news item, an answer, "Hamısı"),
shows only its own background with the system's spinner in the brand's colour in the middle, for at least 350 ms and
until its data is there, then its content fades in over 150 ms. The screen before it is gone at once: nothing
cross-fades, two screens never show through each other. Pushed screens keep the system's push, and going back shows
the screen under as it was. The tabs keep their lists while the messenger is open: after the spinner a tab's list is
scrolled where it was left. With Reduce Motion the content comes without the fade, after the spinner all the same.

The user can answer their own message too: a drag to the right or "Cavabla" in its long-press menu; the quote over the
field says "Siz". Not a deleted message, nor one still on its way. A message on the right answers at 40 pt of drag
rather than 80, which a short one at the screen's edge never had room for.

With `conversation.single` on in the config (the inbox keeps one conversation per user), "Bizə mesaj göndərin", the
list's new conversation and `Clomni.presentNewConversation` open the conversation the server would resume
(`resume_conversation_id` of the conversation list), with its history, instead of an empty new one that jumped to it at
the first message. The server decides which one; when it names none, or is older and sends no such field, a new
conversation as before.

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
short message was refused with "hold to record"). The audio session starts off the main thread and stays up between
messages recorded one after another.

## 1.0.2

Voice messages, as in WhatsApp: hold the microphone to record, slide left to cancel, slide up to lock, listen
before sending; voice bubbles with a filling waveform and 1×, 1.5×, 2× speed. The microphone sits to the right of the
field and turns into send once there is text; the emoji button is gone (the keyboard has emoji). Messages written
offline wait with their clock and go as soon as the network is back. Bare domains such as clomni.ai are links. The
joined line stands before the operator's first message; next to the user's own last message, the company's face. A
flow whose choice leads nowhere gives the composer back. The kept user is greeted by name on the next launch; the
messenger speaks one language online and offline; debug logs reach the system log. The composer stands on the keyboard with no band under it; the launcher shows after a late initialize; a
picked file brings the end of the conversation into sight. Recording needs `NSMicrophoneUsageDescription` in the app's
Info.plist (without it the microphone is not shown); the camera, `NSCameraUsageDescription`.

## 1.0.0

The first release: the Clomni Messenger in the app's own screens (SwiftUI, iOS 15+), with users and identity
verification, the flows' buttons, attachments, ratings, push replies, the unread count and events. The look and the
texts come from the panel. System frameworks only, with a privacy manifest. Distributed through Swift Package Manager
(this repository, tag `1.0.0`); it is not on CocoaPods trunk.
