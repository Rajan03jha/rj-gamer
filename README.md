<p align="center"><img src="docs/logo.svg" width="140" alt="RJ Gamer logo"></p>
<h1 align="center">RJ Gamer</h1>
<p align="center">Made by gamer <b>RAJAN03JHA</b></p>

फ़ोन का **सिर्फ़ गेम** लैपटॉप / OBS पर लाइव दिखाएँ, साथ में फ़ोन का फेस कैम। कोई क्लाउड नहीं, कोई अकाउंट नहीं।
*Stream only your game (not notifications or calls) from an Android phone to OBS, with a phone face cam.*

## क्या-क्या है
- सिर्फ़ चुना हुआ ऐप दिखता है; नोटिफ़िकेशन, स्टेटस बार और कॉल की स्क्रीन नहीं
- कॉल आने पर लाइव चलता रहता है, बस माइक म्यूट होता है
- गेम की आवाज़ + माइक
- फेस कैम: गोल, चौकोर, गोल कोने, लंबा डिब्बा, त्रिकोण, षट्कोण; साइज़ और जगह आपकी
- नोटिफ़िकेशन से स्क्रीन छुपाएँ/दिखाएँ, माइक म्यूट, बंद

## चाहिए
- **Android 14 या नया** फ़ोन। कुछ कंपनियों के फ़ोन में "एक ऐप शेयर करें" विकल्प न हो तो यह प्राइवेसी नहीं मिलेगी
- OBS वाला लैपटॉप, उसी Wi-Fi / फ़ोन के hotspot / USB tethering पर
- iPhone पर नहीं चलता

## APK बनाना (कंप्यूटर पर कुछ install नहीं करना)
1. GitHub पर नया repository बनाएँ और इस फ़ोल्डर की **सारी फ़ाइलें** डालें (`.github` फ़ोल्डर भी)।
2. **Actions** टैब → **Build APK** → पूरा होने तक रुकें।
3. नीचे **RJ-Gamer-APK** डाउनलोड करें, unzip करें, फ़ोन में install करें।

(या Android Studio में खोलकर Run करें।) Actions का APK debug build है; नया version डालने से पहले पुराना uninstall करना पड़ सकता है।

## लाइव करना
1. ऐप खोलें → कैमरे का आकार/जगह चुनें → **लाइव शुरू करें**।
2. **"एक ऐप शेयर करें"** चुनें → अपना गेम। *"पूरी स्क्रीन" कभी नहीं।*
3. OBS → Sources **+** → **Browser** → URL में ऐप वाला लिंक, Width `1920`, Height `1080`, **Control audio via OBS** ✔।
4. गेम में नोटिफ़िकेशन खींचकर **▶ दिखाओ** दबाएँ।

**पहली बार जाँच:** लाइव करने से पहले नोटिफ़िकेशन पैनल खींचें और किसी से कॉल करवाएँ। OBS में ये नहीं दिखने चाहिए।

**OBS में फेस कैम बदलना:** source पर right click → Interact → खींचें (जगह), mouse wheel (साइज़), double click (आकार)।

## अटके तो
- क्वालिटी **720p 30fps** रखें; 5GHz Wi-Fi या USB tethering सबसे अच्छा
- ऐप की battery setting **Unrestricted** करें, फ़ोन को गर्म होने से बचाएँ
- OBS source की properties में **Shutdown source when not visible** बंद रखें
- Do Not Disturb चालू रखें ताकि कॉल से गेम पर असर न पड़े। कुछ गेम या फ़ोन कॉल उठाने पर खुद रुक जाते हैं; यह ऐप के हाथ में नहीं है
- गेम की आवाज़ न आए तो वह गेम audio capture की अनुमति नहीं देता; हेडफ़ोन/स्पीकर की आवाज़ OBS में अलग से लेनी होगी

[Privacy Policy](PRIVACY.md) · [MIT License](LICENSE)
