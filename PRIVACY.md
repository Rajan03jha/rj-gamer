# RJ Gamer: Privacy Policy / प्राइवेसी पॉलिसी

Developer: **RAJAN03JHA** · Effective: 22 December 2026

## हिंदी
**हम आपका कोई डेटा इकट्ठा नहीं करते।** ऐप में कोई अकाउंट, विज्ञापन, analytics या हमारा सर्वर नहीं है।

| चीज़ | क्यों | कहाँ जाती है |
|---|---|---|
| चुने हुए ऐप की स्क्रीन | लाइव दिखाने के लिए | सिर्फ़ आपके लोकल नेटवर्क पर, आपके कंप्यूटर तक |
| गेम/मीडिया की आवाज़ और माइक | लाइव आवाज़ | वही |
| फ्रंट कैमरा (बंद कर सकते हैं) | फेस कैम | वही |
| सेटिंग और लिंक की चाबी | ऐप चलाने के लिए | सिर्फ़ आपके फ़ोन में |

- ऐप कुछ भी रिकॉर्ड नहीं करता। आपका चुना हुआ डिज़ाइन ऐप के अंदर कॉपी होकर रहता है। / Your chosen frame image is copied into app storage.
- "Display over other apps" अनुमति सिर्फ़ फ़ोन पर तैरता कैमरा दिखाने के लिए है। / The overlay permission is used only for the floating camera preview on your phone.
- कॉल का पता सिर्फ़ फ़ोन के audio mode से चलता है। ऐप कॉल, नंबर, कॉन्टैक्ट या मैसेज नहीं पढ़ता। कॉल के दौरान माइक म्यूट रहता है।
- वीडियो और आवाज़ एन्क्रिप्टेड (WebRTC DTLS-SRTP) जाती है। कनेक्शन शुरू करने वाला पेज साधारण HTTP है, इसलिए **सिर्फ़ अपने भरोसेमंद Wi-Fi, hotspot या USB** पर चलाएँ। पब्लिक Wi-Fi पर न चलाएँ।
- लिंक किसी को न दिखाएँ (लाइव पर भी नहीं)। दिख जाए तो ऐप में नई चाबी बनाकर लाइव दोबारा शुरू करें।
- आप OBS से जहाँ लाइव करते हैं (YouTube आदि), वहाँ उस सेवा की पॉलिसी लागू होती है।

**सीमाएँ:** प्राइवेसी तभी है जब आप "एक ऐप" चुनें, "पूरी स्क्रीन" नहीं। गेम के **अंदर** दिखने वाली चीज़ें (in-game chat, नाम) लाइव पर दिखेंगी। स्पीकर पर बजने वाली आवाज़ माइक पकड़ सकता है, इसलिए हेडफ़ोन लगाएँ।

**Subscriber काउंटर (आप चालू करें तभी):** YouTube वाला तरीका हर 30 सेकंड में चैनल का नाम और आपकी API key Google (googleapis.com) को भेजता है। Browser source तरीका आपका दिया लिंक खोलता है, और उस वेबसाइट की policy लागू होती है। API key सिर्फ़ फ़ोन में रहती है। Live comments चालू करने पर आपके लाइव का वीडियो ID और API key Google को भेजी जाती है; comments सिर्फ़ स्क्रीन पर दिखते हैं, सेव नहीं होते।

**कैरेक्टर + subscriber नाम (आप login करें तभी):** आपके Google account से सिर्फ़ पढ़ने की अनुमति (youtube.readonly) ली जाती है और हर 30 सेकंड में Google से आपके हाल के public subscribers पूछे जाते हैं। Client ID, secret, login token और देखे गए channel ID सिर्फ़ आपके फ़ोन में रहते हैं; Logout से token मिट जाता है। नाम बोलने का काम फ़ोन की Text-to-speech सेवा करती है।

## English
**Character + subscriber name (only if you log in):** read-only Google access (youtube.readonly) is used to fetch your recent public subscribers every 30 seconds. Credentials, token and seen channel IDs stay on the phone; Logout removes the token. Names are spoken by the phone's text-to-speech service.

**Subscriber counter (only if you turn it on):** the YouTube option sends the channel name and your API key to Google every 30 seconds; the browser source option loads the link you enter, under that site's policy. Live comments (optional) send your video ID and API key to Google; messages are shown on screen and not saved.

**We (the developer) collect no data.** No accounts, ads, analytics or developer servers. The selected app's screen, game/media audio, microphone and (optionally) front camera are sent only over your local network to your own computer. Nothing is recorded or stored; only settings and the link key are kept on the phone. Calls are detected from the phone's audio mode alone (no call logs, numbers, contacts or messages are read), and the mic is muted during a call. Media is encrypted (DTLS-SRTP); signalling is plain HTTP, so use only a trusted network. Choose "a single app", never "entire screen". Whatever you stream onward through OBS is covered by that platform's policy.

Questions: open an issue on this GitHub repository.

## ब्राउज़र / Browser
ऐप के ब्राउज़र और browser source में खुलने वाली वेबसाइटें (जैसे Google) अपनी privacy policy के हिसाब से आपका डेटा लेती हैं।
Websites opened in the in-app browser or browser sources (for example Google) receive data under their own privacy policies.
