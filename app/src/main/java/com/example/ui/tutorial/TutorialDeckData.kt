package com.example.ui.tutorial

enum class TutorialLanguage(
    val chipLabel: String,
    val localeTag: String
) {
    ENGLISH("English", "en-IN"),
    HINDI("हिंदी", "hi-IN"),
    MARATHI("मराठी", "mr-IN")
}

enum class TutorialHighlightTarget {
    NONE,
    SAVE_BUTTON,
    FIND_BUTTON,
    ALL_ITEMS_BUTTON
}

enum class TutorialAccent {
    BLUE,
    GREEN,
    SLATE
}

data class TutorialSlide(
    val id: String,
    val target: TutorialHighlightTarget,
    val accent: TutorialAccent,
    val stepLabel: Map<TutorialLanguage, String>,
    val title: Map<TutorialLanguage, String>,
    val body: Map<TutorialLanguage, String>,
    val exampleTip: Map<TutorialLanguage, String>,
    val voiceScript: Map<TutorialLanguage, String>,
    val spotlightLabel: Map<TutorialLanguage, String> = emptyMap()
) {
    fun stepLabelFor(lang: TutorialLanguage): String = stepLabel[lang] ?: stepLabel.getValue(TutorialLanguage.ENGLISH)
    fun titleFor(lang: TutorialLanguage): String = title[lang] ?: title.getValue(TutorialLanguage.ENGLISH)
    fun bodyFor(lang: TutorialLanguage): String = body[lang] ?: body.getValue(TutorialLanguage.ENGLISH)
    fun exampleTipFor(lang: TutorialLanguage): String = exampleTip[lang] ?: exampleTip.getValue(TutorialLanguage.ENGLISH)
    fun voiceScriptFor(lang: TutorialLanguage): String = voiceScript[lang] ?: voiceScript.getValue(TutorialLanguage.ENGLISH)
    fun spotlightLabelFor(lang: TutorialLanguage): String = spotlightLabel[lang].orEmpty()
}

object TutorialDeckContent {
    val slides: List<TutorialSlide> = listOf(
        TutorialSlide(
            id = "welcome",
            target = TutorialHighlightTarget.NONE,
            accent = TutorialAccent.BLUE,
            stepLabel = mapOf(
                TutorialLanguage.ENGLISH to "How Yaad Rakho Works",
                TutorialLanguage.HINDI to "याद रखो कैसे काम करता है",
                TutorialLanguage.MARATHI to "याद रखो कसे काम करते"
            ),
            title = mapOf(
                TutorialLanguage.ENGLISH to "Remember Every Item Easily",
                TutorialLanguage.HINDI to "हर सामान आसानी से याद रखें",
                TutorialLanguage.MARATHI to "प्रत्येक वस्तू सहज लक्षात ठेवा"
            ),
            body = mapOf(
                TutorialLanguage.ENGLISH to "Take a photo and speak where you kept something. Ask anytime in English, Hindi, or Marathi and hear your own voice back.",
                TutorialLanguage.HINDI to "सामान की फोटो लें और बोलकर बताएं कि कहाँ रखा है। बाद में English, हिंदी या मराठी में पूछें और अपनी ही आवाज़ में जवाब सुनें।",
                TutorialLanguage.MARATHI to "वस्तूचा फोटो घ्या आणि ती कुठे ठेवली ते बोलून सांगा. नंतर English, हिंदी किंवा मराठीत विचारा आणि स्वतःच्या आवाजात उत्तर ऐका."
            ),
            exampleTip = mapOf(
                TutorialLanguage.ENGLISH to "3 simple steps: Save Item • Find Item • View All",
                TutorialLanguage.HINDI to "सिर्फ 3 आसान कदम: सामान रखें • सामान ढूंढें • सब देखें",
                TutorialLanguage.MARATHI to "फक्त 3 सोप्या पायऱ्या: वस्तू ठेवा • वस्तू शोधा • सर्व पहा"
            ),
            voiceScript = mapOf(
                TutorialLanguage.ENGLISH to "Welcome to Yaad Rakho. Keep track of keys, glasses, medicines, or jars in three simple steps. Take a photo, speak where you kept it, and ask anytime to hear your own voice note back.",
                TutorialLanguage.HINDI to "याद रखो में आपका स्वागत है। अपनी चाबी, चश्मा या दवाई को तीन आसान कदमों में याद रखें। फोटो लें, जगह बोलें, और जब चाहें पूछकर अपनी आवाज़ में जवाब सुनें।",
                TutorialLanguage.MARATHI to "याद रखो मध्ये आपले स्वागत आहे. चावी, चष्मा किंवा औषधे तीन सोप्या पायऱ्यांमध्ये लक्षात ठेवा. फोटो घ्या, जागा बोला आणि कधीही विचारून आपला आवाज पुन्हा ऐका."
            )
        ),
        TutorialSlide(
            id = "save_item",
            target = TutorialHighlightTarget.SAVE_BUTTON,
            accent = TutorialAccent.GREEN,
            stepLabel = mapOf(
                TutorialLanguage.ENGLISH to "Step 1 of 3 • Save",
                TutorialLanguage.HINDI to "कदम 1 / 3 • सामान रखें",
                TutorialLanguage.MARATHI to "पायरी 1 / 3 • वस्तू ठेवा"
            ),
            title = mapOf(
                TutorialLanguage.ENGLISH to "Snap a Photo & Speak Where It Is",
                TutorialLanguage.HINDI to "फोटो लें और जगह बोलकर बताएं",
                TutorialLanguage.MARATHI to "फोटो काढा आणि जागा बोलून सांगा"
            ),
            body = mapOf(
                TutorialLanguage.ENGLISH to "Tap the green Save Item button, take a photo, then speak naturally. Tap Done Speaking when finished and confirm Save.",
                TutorialLanguage.HINDI to "हरे 'सामान रखें' बटन को दबाएं, फोटो लें और आराम से बोलें कि सामान कहाँ रखा है। बोलने के बाद 'हो गया' दबाएं और सहेजें।",
                TutorialLanguage.MARATHI to "हिरव्या 'वस्तू ठेवा' बटणावर दाबा, फोटो काढा आणि वस्तू कुठे ठेवली ते सांगा. बोलून झाल्यावर 'हो गया' दाबा आणि जतन करा."
            ),
            exampleTip = mapOf(
                TutorialLanguage.ENGLISH to "Try saying: \"Reading glasses are on the dining table\"",
                TutorialLanguage.HINDI to "उदाहरण: \"मेरा चश्मा डाइनिंग टेबल पर रखा है\"",
                TutorialLanguage.MARATHI to "उदाहरण: \"माझा चष्मा डायनिंग टेबलवर ठेवला आहे\""
            ),
            spotlightLabel = mapOf(
                TutorialLanguage.ENGLISH to "Green Button: Save Item (समान रखें)",
                TutorialLanguage.HINDI to "हरा बटन: Save Item (समान रखें)",
                TutorialLanguage.MARATHI to "हिरवे बटण: Save Item (समान रखें)"
            ),
            voiceScript = mapOf(
                TutorialLanguage.ENGLISH to "Step one, Save Item. Tap the green Save Item button, point your camera at the object, and press Take Photo. Right after the photo, speak where you kept it, then tap Done Speaking.",
                TutorialLanguage.HINDI to "पहला कदम, सामान रखें। हरे बटन पर दबाएं, कैमरे से फोटो लें और बताएं कि आपने सामान कहाँ रखा है। फिर हो गया दबाकर सहेजें।",
                TutorialLanguage.MARATHI to "पहिली पायरी, वस्तू ठेवा. हिरव्या बटणावर दाबा, फोटो काढा आणि वस्तू कुठे ठेवली आहे ते बोला. नंतर जतन करा."
            )
        ),
        TutorialSlide(
            id = "find_item",
            target = TutorialHighlightTarget.FIND_BUTTON,
            accent = TutorialAccent.BLUE,
            stepLabel = mapOf(
                TutorialLanguage.ENGLISH to "Step 2 of 3 • Find",
                TutorialLanguage.HINDI to "कदम 2 / 3 • सामान ढूंढें",
                TutorialLanguage.MARATHI to "पायरी 2 / 3 • वस्तू शोधा"
            ),
            title = mapOf(
                TutorialLanguage.ENGLISH to "Ask Out Loud in Any Language",
                TutorialLanguage.HINDI to "अपनी भाषा में पूछकर तुरंत ढूंढें",
                TutorialLanguage.MARATHI to "तुमच्या भाषेत विचारून लगेच शोधा"
            ),
            body = mapOf(
                TutorialLanguage.ENGLISH to "Tap the blue Find Item button and ask for your item in English, Hindi, or Marathi. Yaad Rakho opens the photo and plays your voice clue!",
                TutorialLanguage.HINDI to "नीले 'सामान ढूंढें' बटन पर दबाएं और पूछें कि आपका सामान कहाँ है। ऐप तुरंत उसकी फोटो दिखाएगा और आपकी आवाज़ सुनाएगा।",
                TutorialLanguage.MARATHI to "निळ्या 'वस्तू शोधा' बटणावर दाबा आणि तुमची वस्तू कुठे आहे ते विचारा. ॲप लगेच फोटो दाखवेल आणि तुमचा आवाज ऐकवेल."
            ),
            exampleTip = mapOf(
                TutorialLanguage.ENGLISH to "Even cross-language works: ask \"Chabi\" to find \"House Keys\"!",
                TutorialLanguage.HINDI to "आप अलग भाषा में भी पूछ सकते हैं, जैसे 'Pickle Jar' के लिए 'अचार की बरनी'।",
                TutorialLanguage.MARATHI to "दुसऱ्या भाषेतही शोधता येते — जसे 'Pickle Jar' साठी 'लोणच्याची बरणी'!"
            ),
            spotlightLabel = mapOf(
                TutorialLanguage.ENGLISH to "Blue Button: Find Item (समान ढूंढें)",
                TutorialLanguage.HINDI to "नीला बटन: Find Item (समान ढूंढें)",
                TutorialLanguage.MARATHI to "निळे बटण: Find Item (समान ढूंढें)"
            ),
            voiceScript = mapOf(
                TutorialLanguage.ENGLISH to "Step two, Find Item. Tap the blue Find Item button and ask what you are looking for in English, Hindi, or Marathi. Yaad Rakho shows the saved photo and plays back your own voice recording.",
                TutorialLanguage.HINDI to "दूसरा कदम, सामान ढूंढें। नीले बटन पर दबाएं और बोलकर पूछें कि आप क्या ढूंढ रहे हैं। ऐप फोटो दिखाकर आपकी ही आवाज़ सुनाएगा।",
                TutorialLanguage.MARATHI to "दुसरी पायरी, वस्तू शोधा. निळ्या बटणावर दाबा आणि तुम्हाला काय हवे आहे ते विचारा. ॲप फोटो दाखवून तुमचा आवाज ऐकवेल."
            )
        ),
        TutorialSlide(
            id = "all_items",
            target = TutorialHighlightTarget.ALL_ITEMS_BUTTON,
            accent = TutorialAccent.SLATE,
            stepLabel = mapOf(
                TutorialLanguage.ENGLISH to "Step 3 of 3 • Browse & Safety",
                TutorialLanguage.HINDI to "कदम 3 / 3 • सब देखें",
                TutorialLanguage.MARATHI to "पायरी 3 / 3 • सर्व पहा"
            ),
            title = mapOf(
                TutorialLanguage.ENGLISH to "Browse All Items & Clear Anytime",
                TutorialLanguage.HINDI to "सभी सामान देखें और गलती होने पर साफ़ करें",
                TutorialLanguage.MARATHI to "सर्व वस्तू पहा आणि कधीही पुन्हा प्रयत्न करा"
            ),
            body = mapOf(
                TutorialLanguage.ENGLISH to "Tap All Saved Items to see large photo cards anytime. If you move an item or a recording takes too long, tap Clear & Try Again to start fresh.",
                TutorialLanguage.HINDI to "'सब देखें' बटन से सभी फोटो एक साथ देखें। अगर कभी रिकॉर्डिंग में देरी हो तो 'Clear & Try Again' दबाकर फिर से शुरू कर सकते हैं।",
                TutorialLanguage.MARATHI to "'सर्व पहा' मधून सर्व जतन केलेल्या वस्तू पहा. जर रेकॉर्डिंगला वेळ लागला तर 'Clear & Try Again' दाबून पुन्हा सुरू करू शकता."
            ),
            exampleTip = mapOf(
                TutorialLanguage.ENGLISH to "Saved items stay safely synced to your Google account.",
                TutorialLanguage.HINDI to "आपका सारा डेटा आपके गूगल खाते में सुरक्षित रहता है।",
                TutorialLanguage.MARATHI to "तुमची सर्व माहिती तुमच्या Google खात्यावर सुरक्षित राहते."
            ),
            spotlightLabel = mapOf(
                TutorialLanguage.ENGLISH to "Slate Button: All Saved Items (सब देखें)",
                TutorialLanguage.HINDI to "स्लेट बटन: All Saved Items (सब देखें)",
                TutorialLanguage.MARATHI to "स्लेट बटण: All Saved Items (सब देखें)"
            ),
            voiceScript = mapOf(
                TutorialLanguage.ENGLISH to "Step three, All Saved Items. Tap the bottom button to see all your photos in one place, update an item's location, or archive old items. And if anything ever takes too long, tap Clear and Try Again anytime.",
                TutorialLanguage.HINDI to "तीसरा कदम, सब देखें। नीचे वाले बटन से आप अपने सभी सहेजे हुए सामान देख सकते हैं, नई जगह अपडेट कर सकते हैं, या जरूरत पड़ने पर साफ़ करके फिर से कोशिश कर सकते हैं।",
                TutorialLanguage.MARATHI to "तिसरी पायरी, सर्व पहा. तळाच्या बटणावरून तुम्ही सर्व वस्तू पाहू शकता, नवीन जागा बदलू शकता किंवा कधीही पुन्हा प्रयत्न करू शकता."
            )
        )
    )
}
