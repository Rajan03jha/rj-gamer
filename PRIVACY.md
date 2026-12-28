# RJ Gamer: Privacy Policy / प्राइवेसी पॉलिसी

Developer: **RAJAN03JHA** · Effective: 28 December 2026

## हिंदी
ऐप में कोई अकाउंट, विज्ञापन या हमारा सर्वर नहीं है। **इस्तेमाल की गिनती वैकल्पिक है (v1.14 से):** आप "हाँ" कहें तभी Google Firebase Analytics चालू होता है। तब ऐप इंस्टॉल का एक random ID, ऐप खुलने और इस्तेमाल के events, ऐप का version, फ़ोन का मॉडल, Android version, भाषा और अंदाज़न देश/इलाका (IP address से) Google को जाते हैं। विज्ञापन ID, GPS लोकेशन, नाम, नंबर, स्क्रीन या आवाज़ नहीं भेजी जाती। डेवलपर को Firebase में कुल आँकड़े दिखते हैं। ऐप के "📊 इस्तेमाल की गिनती" बटन से कभी भी बंद कर सकते हैं। [Firebase privacy](https://firebase.google.com/support/privacy)।

| चीज़ | क्यों | कहाँ जाती है |
|---|---|---|
| चुने हुए ऐप की स्क्रीन | लाइव दिखाने के लिए | सिर्फ़ आपके लोकल नेटवर्क पर, आपके कंप्यूटर तक |
| गेम/मीडिया की आवाज़ और माइक | लाइव आवाज़ | वही |
| फ्रंट कैमरा (बंद कर सकते हैं) | फेस कैम | वही |
| सेटिंग और लिंक की चाबी | ऐप चलाने के लिए | आपके फ़ोन में (लिंक के साथ आपका कंप्यूटर चाबी वापस भेजता है) |
| आपकी चुनी फ़ोटो / GIF / वीडियो | फ्रेम, बैनर, कैरेक्टर, QR बॉक्स | ऐप के अंदर कॉपी; फ्रेम लोकल नेटवर्क पर दिखाने वाले पेज को भी जाता है |
| YouTube API key, Client ID/secret, login token (आप डालें तभी) | काउंटर, comments, subscriber नाम | फ़ोन में; ज़रूरत पर Google को |
| ऐप के ब्राउज़र की cookies और site data | वेबसाइट चलाने और login याद रखने के लिए | फ़ोन में; संबंधित वेबसाइट को |

- ऐप कुछ भी रिकॉर्ड नहीं करता। आपका चुना हुआ डिज़ाइन ऐप के अंदर कॉपी होकर रहता है। / Your chosen frame image is copied into app storage.
- "Display over other apps" अनुमति तैरता कैमरा, मेन्यू, बैनर, काउंटर, comments, कैरेक्टर, QR बॉक्स, वेटिंग स्क्रीन और ब्राउज़र दिखाने के लिए है। / The overlay permission is used for the floating camera, menu, banner, counter, comments, character, QR box, waiting screen and browser.
- कॉल का पता सिर्फ़ फ़ोन के audio mode से चलता है। ऐप कॉल, नंबर, कॉन्टैक्ट या मैसेज नहीं पढ़ता। कॉल के दौरान माइक म्यूट रहता है।
- वीडियो और आवाज़ एन्क्रिप्टेड (WebRTC DTLS-SRTP) जाती है। कनेक्शन शुरू करने वाला पेज साधारण HTTP है, इसलिए **सिर्फ़ अपने भरोसेमंद Wi-Fi, hotspot या USB** पर चलाएँ। पब्लिक Wi-Fi पर न चलाएँ।
- लिंक किसी को न दिखाएँ (लाइव पर भी नहीं)। दिख जाए तो ऐप में नई चाबी बनाकर लाइव दोबारा शुरू करें।
- आप OBS से जहाँ लाइव करते हैं (YouTube आदि), वहाँ उस सेवा की पॉलिसी लागू होती है।

**सीमाएँ:** प्राइवेसी तभी है जब आप "एक ऐप" चुनें, "पूरी स्क्रीन" नहीं। गेम के **अंदर** दिखने वाली चीज़ें (in-game chat, नाम) लाइव पर दिखेंगी। स्पीकर पर बजने वाली आवाज़ माइक पकड़ सकता है, इसलिए हेडफ़ोन लगाएँ।

**Subscriber काउंटर (आप चालू करें तभी):** YouTube वाला तरीका हर 30 सेकंड में चैनल का नाम और आपकी API key Google (googleapis.com) को भेजता है। Browser source तरीका आपका दिया लिंक खोलता है, और उस वेबसाइट की policy लागू होती है। API key सिर्फ़ फ़ोन में रहती है। Live comments चालू करने पर आपके लाइव का वीडियो ID और API key Google को भेजी जाती है; comments सिर्फ़ स्क्रीन पर दिखते हैं, सेव नहीं होते।

**कैरेक्टर + subscriber नाम (आप login करें तभी):** आपके Google account से सिर्फ़ पढ़ने की अनुमति (youtube.readonly) ली जाती है और हर 30 सेकंड में Google से आपके हाल के public subscribers पूछे जाते हैं। Client ID, secret, login token और देखे गए channel ID सिर्फ़ आपके फ़ोन में रहते हैं; Logout से token मिट जाता है। नाम बोलने का काम फ़ोन की Text-to-speech सेवा करती है।

## YouTube API, डेटा हटाना / Deleting your data
YouTube वाली सुविधाएँ YouTube API Services का उपयोग करती हैं। इन्हें इस्तेमाल करने पर [YouTube Terms of Service](https://www.youtube.com/t/terms) और [Google Privacy Policy](https://policies.google.com/privacy) लागू होती हैं।
These features use YouTube API Services and are subject to the YouTube Terms of Service and Google Privacy Policy.

- Logout फ़ोन से login token हटाता है। Google में ऐप की अनुमति रद्द करने के लिए: https://myaccount.google.com/permissions
- API key, Client secret, cookies और बाकी सारा डेटा मिटाने के लिए ऐप का storage clear करें या ऐप uninstall करें।

Logout removes the token from the phone; revoke access at the link above. Clear the app's storage or uninstall to delete everything else.

## English
**Character + subscriber name (only if you log in):** read-only Google access (youtube.readonly) is used to fetch your recent public subscribers every 30 seconds. Credentials, token and seen channel IDs stay on the phone; Logout removes the token. Names are spoken by the phone's text-to-speech service.

**Subscriber counter (only if you turn it on):** the YouTube option sends the channel name and your API key to Google every 30 seconds; the browser source option loads the link you enter, under that site's policy. Live comments (optional) send your video ID and API key to Google; messages are shown on screen and not saved.

**Optional usage statistics (from v1.14):** only if you tap Allow, Google Firebase Analytics receives a random app-instance ID, app usage events, app version, device model, Android version, language and approximate country/region (derived from IP address). No advertising ID, GPS location, name, number, screen or audio. The developer sees aggregate reports. Turn it off any time with the "📊" button in the app. No accounts, ads or developer servers. The selected app's screen, game/media audio, microphone and (optionally) front camera are sent only over your local network to your own computer. Nothing is recorded. Settings, the link key, images or videos you pick, any API credentials you enter and in-app browser cookies are stored on the phone. Calls are detected from the phone's audio mode alone (no call logs, numbers, contacts or messages are read), and the mic is muted during a call. Media is encrypted (DTLS-SRTP); signalling is plain HTTP, so use only a trusted network. Choose "a single app", never "entire screen". Whatever you stream onward through OBS is covered by that platform's policy.

Questions: open an issue on this GitHub repository.

## ब्राउज़र / Browser
ऐप के ब्राउज़र और browser source में खुलने वाली वेबसाइटें (जैसे Google) अपनी privacy policy के हिसाब से आपका डेटा लेती हैं।
Websites opened in the in-app browser or browser sources (for example Google) receive data under their own privacy policies.
