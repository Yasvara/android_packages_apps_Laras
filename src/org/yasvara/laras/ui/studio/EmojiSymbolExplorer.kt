/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.laras.ui.studio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class GlyphEntry(
    val glyph: String,
    val name: String,
    val keywords: String,
    val category: String,
    val isEmoji: Boolean,
)

private fun codepointsLabel(text: String): String {
    val sb = StringBuilder()
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        if (sb.isNotEmpty()) sb.append(' ')
        sb.append("U+").append(cp.toString(16).uppercase().padStart(4, '0'))
        i += Character.charCount(cp)
    }
    return sb.toString()
}

private fun buildEmojiCatalog(): List<GlyphEntry> {
    val list = ArrayList<GlyphEntry>(620)
    fun add(cat: String, vararg items: Pair<String, String>) {
        for ((g, desc) in items) {
            val parts = desc.split('|')
            val name = parts[0]
            val kw = if (parts.size > 1) parts[1] else name
            list.add(GlyphEntry(g, name, kw, cat, isEmoji = true))
        }
    }

    add(
        "Smileys",
        "😀" to "Grinning Face|happy smile grin",
        "😃" to "Grinning Big Eyes|happy joy",
        "😄" to "Grinning Smiling Eyes|happy laugh",
        "😁" to "Beaming Face|grin teeth",
        "😆" to "Grinning Squinting|xd laugh haha",
        "😅" to "Grinning Sweat|nervous relief",
        "🤣" to "Rolling Laughing|rofl lol",
        "😂" to "Tears of Joy|lol laugh cry",
        "🙂" to "Slightly Smiling|ok fine",
        "🙃" to "Upside Down|sarcasm silly",
        "🫠" to "Melting Face|hot embarrassed",
        "😉" to "Winking Face|wink flirt",
        "😊" to "Smiling Eyes|blush warm",
        "😇" to "Halo Smile|angel innocent",
        "🥰" to "Smiling Hearts|love crush",
        "😍" to "Heart Eyes|love adore",
        "🤩" to "Star Struck|wow excited",
        "😘" to "Blowing Kiss|love muah",
        "😗" to "Kissing Face|kiss",
        "☺️" to "Smiling Face|blush",
        "😚" to "Kissing Closed Eyes|kiss",
        "😙" to "Kissing Smiling Eyes|kiss",
        "🥲" to "Smiling Tear|proud bittersweet",
        "😋" to "Savoring Food|yum delicious",
        "😛" to "Tongue Out|playful",
        "😜" to "Winking Tongue|crazy silly",
        "🤪" to "Zany Face|goofy wild",
        "😝" to "Squinting Tongue|bleh",
        "🤑" to "Money Mouth|rich cash dollar",
        "🤗" to "Hugging Face|hug warm",
        "🤭" to "Hand Over Mouth|oops giggle",
        "🫢" to "Open Eyes Hand Mouth|gasp shock",
        "🫣" to "Peeking Eye|shy peek",
        "🤫" to "Shushing Face|quiet secret",
        "🤔" to "Thinking Face|hmm wonder",
        "🫡" to "Saluting Face|yes sir respect",
        "🤐" to "Zipper Mouth|secret silent",
        "🤨" to "Raised Eyebrow|skeptic sus",
        "😐" to "Neutral Face|meh blank",
        "😑" to "Expressionless|done tired",
        "😶" to "No Mouth|speechless",
        "🫥" to "Dotted Line Face|invisible",
        "😶‍🌫️" to "Face in Clouds|foggy zwj",
        "😏" to "Smirking Face|smug sly",
        "😒" to "Unamused Face|annoyed",
        "🙄" to "Rolling Eyes|whatever",
        "😬" to "Grimacing Face|awkward cringe",
        "😮‍💨" to "Face Exhaling|sigh relief zwj",
        "🤥" to "Lying Face|pinocchio",
        "🫨" to "Shaking Face|shock vibrate",
        "😌" to "Relieved Face|calm peace",
        "😔" to "Pensive Face|sad sorry",
        "😪" to "Sleepy Face|tired",
        "🤤" to "Drooling Face|hungry",
        "😴" to "Sleeping Face|zzz nap",
        "😷" to "Medical Mask|sick flu",
        "🤒" to "Thermometer Face|fever sick",
        "🤕" to "Head Bandage|hurt injured",
        "🤢" to "Nauseated Face|gross sick",
        "🤮" to "Vomiting Face|puke sick",
        "🤧" to "Sneezing Face|achoo cold",
        "🥵" to "Hot Face|sweat heat",
        "🥶" to "Cold Face|freezing ice",
        "🥴" to "Woozy Face|dizzy drunk",
        "😵" to "Dizzy Face|knocked out",
        "😵‍💫" to "Spiral Eyes|hypnotized zwj",
        "🤯" to "Exploding Head|mindblown shock",
        "🤠" to "Cowboy Hat|yeehaw western",
        "🥳" to "Partying Face|celebrate birthday",
        "🥸" to "Disguised Face|incognito glasses",
        "😎" to "Sunglasses|cool shade",
        "🤓" to "Nerd Face|geek study",
        "🧐" to "Monocle Face|inspect classy",
        "😕" to "Confused Face|unsure",
        "🫤" to "Diagonal Mouth|meh skeptic",
        "😟" to "Worried Face|anxious",
        "🙁" to "Slightly Frowning|sad",
        "☹️" to "Frowning Face|sad",
        "😮" to "Open Mouth|surprised",
        "😯" to "Hushed Face|quiet shock",
        "😲" to "Astonished Face|amazed",
        "😳" to "Flushed Face|embarrassed",
        "🥺" to "Pleading Face|puppy eyes please",
        "🥹" to "Holding Back Tears|touched",
        "😦" to "Frowning Open Mouth|uh oh",
        "😧" to "Anguished Face|pain",
        "😨" to "Fearful Face|scared",
        "😰" to "Anxious Sweat|nervous",
        "😥" to "Sad Relieved|whew",
        "😢" to "Crying Face|tear sad",
        "😭" to "Loudly Crying|sob bawling",
        "😱" to "Screaming Fear|horror omg",
        "😖" to "Confounded Face|frustrated",
        "😣" to "Persevering Face|struggle",
        "😞" to "Disappointed Face|letdown",
        "😓" to "Downcast Sweat|stressed",
        "😩" to "Weary Face|exhausted",
        "😫" to "Tired Face|ugh",
        "🥱" to "Yawning Face|bored sleepy",
        "😤" to "Steam From Nose|triumph mad",
        "😡" to "Enraged Face|angry red",
        "😠" to "Angry Face|mad",
        "🤬" to "Cursing Face|swear bleep",
        "😈" to "Smiling Devil|horns evil",
        "👿" to "Angry Devil|imp",
        "💀" to "Skull|dead rip skeleton",
        "☠️" to "Skull Crossbones|poison pirate",
        "💩" to "Pile of Poo|poop funny",
        "🤡" to "Clown Face|circus silly",
        "👹" to "Ogre|oni monster",
        "👺" to "Goblin|tengu mask",
        "👻" to "Ghost|boo halloween",
        "👽" to "Alien|ufo space",
        "👾" to "Alien Monster|arcade game",
        "🤖" to "Robot|bot ai android",
        "😺" to "Grinning Cat|kitty",
        "😸" to "Smiling Cat|happy cat",
        "😹" to "Joy Cat|laughing cat",
        "😻" to "Heart Eyes Cat|love cat",
        "😼" to "Wry Smile Cat|smirk cat",
        "😽" to "Kissing Cat|cat",
        "🙀" to "Weary Cat|shocked cat",
        "😿" to "Crying Cat|sad cat",
        "😾" to "Pouting Cat|grumpy cat",
        "🙈" to "See No Evil|monkey",
        "🙉" to "Hear No Evil|monkey",
        "🙊" to "Speak No Evil|monkey",
    )

    add(
        "People & Hands",
        "👋" to "Waving Hand|hello bye wave",
        "🤚" to "Raised Back Hand|stop",
        "🖐️" to "Hand Splayed|five high five",
        "✋" to "Raised Hand|stop halt",
        "🖖" to "Vulcan Salute|spock live long",
        "🫱" to "Rightwards Hand|reach",
        "🫲" to "Leftwards Hand|reach",
        "🫳" to "Palm Down|drop",
        "🫴" to "Palm Up|offer",
        "👌" to "OK Hand|perfect nice",
        "🤌" to "Pinched Fingers|chef kiss italian",
        "🤏" to "Pinching Hand|tiny small",
        "✌️" to "Victory Hand|peace two",
        "🤞" to "Crossed Fingers|luck hope",
        "🫰" to "Finger Heart|snap money love",
        "🤟" to "Love You Gesture|rock ily",
        "🤘" to "Sign of Horns|metal rock",
        "🤙" to "Call Me Hand|shaka hang loose",
        "👈" to "Point Left|back",
        "👉" to "Point Right|next",
        "👆" to "Point Up|above",
        "🖕" to "Middle Finger|rude",
        "👇" to "Point Down|below",
        "☝️" to "Index Up|one wait",
        "🫵" to "Point At Viewer|you",
        "👍" to "Thumbs Up|like yes good",
        "👍🏻" to "Thumbs Up Light|skin tone",
        "👍🏼" to "Thumbs Up Med Light|skin tone",
        "👍🏽" to "Thumbs Up Medium|skin tone",
        "👍🏾" to "Thumbs Up Med Dark|skin tone",
        "👍🏿" to "Thumbs Up Dark|skin tone",
        "👎" to "Thumbs Down|dislike no bad",
        "✊" to "Raised Fist|power solid",
        "👊" to "Oncoming Fist|punch brofist",
        "🤛" to "Left Fist|bump",
        "🤜" to "Right Fist|bump",
        "👏" to "Clapping Hands|applause bravo",
        "🙌" to "Raising Hands|hooray praise",
        "🫶" to "Heart Hands|love appreciation",
        "👐" to "Open Hands|hug jazz",
        "🤲" to "Palms Up Together|prayer dua",
        "🤝" to "Handshake|deal agree",
        "🙏" to "Folded Hands|please thanks pray",
        "✍️" to "Writing Hand|write sign",
        "💅" to "Nail Polish|sassy glam",
        "🤳" to "Selfie|phone camera",
        "💪" to "Flexed Biceps|strong gym muscle",
        "🦾" to "Mechanical Arm|cyber prosthetic",
        "🦵" to "Leg|kick",
        "🦶" to "Foot|step",
        "👂" to "Ear|listen hear",
        "👃" to "Nose|smell",
        "🧠" to "Brain|smart think mind",
        "🫀" to "Anatomical Heart|organ pulse",
        "🫁" to "Lungs|breathe",
        "🦷" to "Tooth|dentist",
        "🦴" to "Bone|skeleton",
        "👀" to "Eyes|look watch see",
        "👁️" to "Eye|vision",
        "👅" to "Tongue|taste",
        "👄" to "Mouth|lips",
        "🫦" to "Biting Lip|nervous",
        "👶" to "Baby|child infant",
        "🧒" to "Child|kid",
        "👦" to "Boy|kid",
        "👧" to "Girl|kid",
        "🧑" to "Person|adult",
        "👨" to "Man|male",
        "👩" to "Woman|female",
        "🧓" to "Older Person|elder",
        "👨‍💻" to "Man Technologist|coder dev zwj",
        "👩‍💻" to "Woman Technologist|coder dev zwj",
        "🧑‍🚀" to "Astronaut|space zwj",
        "🧑‍🎨" to "Artist|painter zwj",
        "🧑‍🍳" to "Chef|cook zwj",
        "🧑‍⚕️" to "Health Worker|doctor nurse zwj",
        "🥷" to "Ninja|stealth",
        "🦸" to "Superhero|hero",
        "🧙" to "Mage|wizard magic",
        "🧚" to "Fairy|magic",
        "🧛" to "Vampire|dracula",
        "🧜" to "Merperson|mermaid",
        "🧝" to "Elf|fantasy",
        "🧞" to "Genie|wish",
        "🧟" to "Zombie|undead",
        "💃" to "Woman Dancing|salsa party",
        "🕺" to "Man Dancing|disco",
        "🏃" to "Running|jog fast",
        "🧘" to "Lotus Position|yoga zen",
        "👨‍👩‍👧‍👦" to "Family|parents kids zwj",
        "🫂" to "People Hugging|embrace",
    )

    add(
        "Animals & Nature",
        "🐶" to "Dog Face|puppy pet",
        "🐱" to "Cat Face|kitty meow",
        "🐭" to "Mouse Face|rodent",
        "🐹" to "Hamster|pet",
        "🐰" to "Rabbit Face|bunny",
        "🦊" to "Fox|clever",
        "🐻" to "Bear|grizzly",
        "🐼" to "Panda|bamboo",
        "🐻‍❄️" to "Polar Bear|arctic zwj",
        "🐨" to "Koala|australia",
        "🐯" to "Tiger Face|cat wild",
        "🦁" to "Lion|king roar",
        "🐮" to "Cow Face|moo",
        "🐷" to "Pig Face|oink",
        "🐸" to "Frog|ribbit",
        "🐵" to "Monkey Face|ape",
        "🐔" to "Chicken|rooster",
        "🐧" to "Penguin|linux tux",
        "🐦" to "Bird|tweet",
        "🦅" to "Eagle|freedom",
        "🦆" to "Duck|quack",
        "🦉" to "Owl|night wise",
        "🦇" to "Bat|night",
        "🐺" to "Wolf|howl",
        "🐴" to "Horse Face|pony",
        "🦄" to "Unicorn|magic rainbow",
        "🐝" to "Honeybee|buzz",
        "🐛" to "Bug|insect",
        "🦋" to "Butterfly|wings",
        "🐌" to "Snail|slow",
        "🐞" to "Lady Beetle|ladybug",
        "🐜" to "Ant|insect",
        "🕷️" to "Spider|web",
        "🦂" to "Scorpion|desert",
        "🐢" to "Turtle|slow",
        "🐍" to "Snake|python",
        "🦎" to "Lizard|gecko",
        "🦖" to "T-Rex|dinosaur",
        "🦕" to "Sauropod|dinosaur",
        "🐙" to "Octopus|sea",
        "🦑" to "Squid|ocean",
        "🦐" to "Shrimp|prawn",
        "🦞" to "Lobster|seafood",
        "🦀" to "Crab|rustacean rust",
        "🐡" to "Blowfish|puffer",
        "🐠" to "Tropical Fish|sea",
        "🐟" to "Fish|swim",
        "🐬" to "Dolphin|ocean",
        "🐳" to "Spouting Whale|docker sea",
        "🦈" to "Shark|jaws",
        "🐊" to "Crocodile|gator",
        "🐘" to "Elephant|big",
        "🦒" to "Giraffe|tall",
        "🦘" to "Kangaroo|hop",
        "🐉" to "Dragon|fire mythical",
        "🐦‍🔥" to "Phoenix|fire bird rebirth zwj",
        "🌵" to "Cactus|desert",
        "🌲" to "Evergreen Tree|pine forest",
        "🌳" to "Deciduous Tree|nature",
        "🌴" to "Palm Tree|tropical beach",
        "🌱" to "Seedling|sprout grow",
        "🌿" to "Herb|leaf green",
        "☘️" to "Shamrock|clover",
        "🍀" to "Four Leaf Clover|lucky",
        "🍁" to "Maple Leaf|autumn fall",
        "🍂" to "Fallen Leaf|autumn",
        "🍄" to "Mushroom|fungi",
        "💐" to "Bouquet|flowers",
        "🌷" to "Tulip|flower",
        "🌹" to "Rose|romance flower",
        "🌺" to "Hibiscus|flower",
        "🌸" to "Cherry Blossom|sakura spring",
        "🌼" to "Blossom|flower",
        "🌻" to "Sunflower|sun",
        "🌞" to "Sun With Face|bright",
        "🌝" to "Full Moon Face|night",
        "🌑" to "New Moon|dark",
        "🌒" to "Waxing Crescent|moon",
        "🌓" to "First Quarter Moon|moon",
        "🌔" to "Waxing Gibbous|moon",
        "🌕" to "Full Moon|night",
        "🌙" to "Crescent Moon|night sleep",
        "⭐" to "Star|favorite gold",
        "🌟" to "Glowing Star|shine sparkle",
        "🌠" to "Shooting Star|wish",
        "🌌" to "Milky Way|galaxy space",
        "☁️" to "Cloud|weather",
        "⛅" to "Sun Behind Cloud|partly cloudy",
        "⛈️" to "Storm Cloud|thunder lightning",
        "🌧️" to "Rain Cloud|wet",
        "❄️" to "Snowflake|winter cold",
        "⚡" to "High Voltage|lightning fast charge",
        "🔥" to "Fire|flame hot lit",
        "💧" to "Droplet|water tear",
        "🌊" to "Water Wave|ocean surf",
        "🌈" to "Rainbow|colors pride",
        "☄️" to "Comet|space",
    )

    add(
        "Food & Drink",
        "🍎" to "Red Apple|fruit",
        "🍏" to "Green Apple|fruit",
        "🍐" to "Pear|fruit",
        "🍊" to "Tangerine|orange",
        "🍋" to "Lemon|citrus sour",
        "🍋‍🟩" to "Lime|citrus green zwj",
        "🍌" to "Banana|fruit",
        "🍉" to "Watermelon|summer",
        "🍇" to "Grapes|fruit",
        "🍓" to "Strawberry|berry",
        "🫐" to "Blueberries|berry",
        "🍒" to "Cherries|fruit",
        "🍑" to "Peach|fruit",
        "🥭" to "Mango|tropical",
        "🍍" to "Pineapple|tropical",
        "🥥" to "Coconut|palm",
        "🥝" to "Kiwi|fruit",
        "🍅" to "Tomato|veggie",
        "🥑" to "Avocado|guac",
        "🥦" to "Broccoli|veggie",
        "🌽" to "Ear of Corn|maize",
        "🌶️" to "Hot Pepper|spicy chili",
        "🧄" to "Garlic|spice",
        "🧅" to "Onion|veggie",
        "🥔" to "Potato|starch",
        "🍞" to "Bread|loaf",
        "🥐" to "Croissant|bakery french",
        "🥖" to "Baguette|bread",
        "🧀" to "Cheese Wedge|dairy",
        "🥚" to "Egg|breakfast",
        "🍳" to "Cooking|fried egg",
        "🥞" to "Pancakes|breakfast",
        "🧇" to "Waffle|breakfast",
        "🥓" to "Bacon|meat",
        "🥩" to "Cut of Meat|steak",
        "🍗" to "Poultry Leg|chicken",
        "🍔" to "Hamburger|burger fast food",
        "🍟" to "French Fries|chips",
        "🍕" to "Pizza|slice cheese",
        "🌭" to "Hot Dog|sausage",
        "🥪" to "Sandwich|lunch",
        "🌮" to "Taco|mexican",
        "🌯" to "Burrito|wrap",
        "🍜" to "Steaming Bowl|ramen noodles",
        "🍝" to "Spaghetti|pasta",
        "🍛" to "Curry Rice|indian japanese",
        "🍣" to "Sushi|japanese fish",
        "🍱" to "Bento Box|japanese lunch",
        "🥟" to "Dumpling|gyoza dimsum",
        "🍤" to "Fried Shrimp|tempura",
        "🍙" to "Rice Ball|onigiri",
        "🍚" to "Cooked Rice|bowl",
        "🍦" to "Soft Ice Cream|dessert",
        "🍧" to "Shaved Ice|dessert",
        "🍨" to "Ice Cream|dessert",
        "🍩" to "Doughnut|donut sweet",
        "🍪" to "Cookie|biscuit",
        "🎂" to "Birthday Cake|party",
        "🍰" to "Shortcake|cake dessert",
        "🧁" to "Cupcake|muffin",
        "🍫" to "Chocolate Bar|sweet",
        "🍬" to "Candy|sweet",
        "🍭" to "Lollipop|candy",
        "🍮" to "Custard|pudding",
        "🍯" to "Honey Pot|sweet",
        "☕" to "Hot Beverage|coffee espresso cafe",
        "🍵" to "Teacup|matcha green tea",
        "🧋" to "Bubble Tea|boba milk tea",
        "🧃" to "Beverage Box|juice",
        "🥛" to "Glass of Milk|dairy",
        "🍺" to "Beer Mug|drink",
        "🍻" to "Clinking Beer|cheers",
        "🥂" to "Clinking Glasses|champagne toast",
        "🍷" to "Wine Glass|drink",
        "🍸" to "Cocktail Glass|martini",
        "🍹" to "Tropical Drink|vacation",
        "🧊" to "Ice Cube|cold",
    )

    add(
        "Travel & Places",
        "🚗" to "Automobile|car drive",
        "🚕" to "Taxi|cab",
        "🚙" to "SUV|car",
        "🚌" to "Bus|transit",
        "🚎" to "Trolleybus|transit",
        "🏎️" to "Racing Car|f1 speed",
        "🚓" to "Police Car|cop",
        "🚑" to "Ambulance|emergency",
        "🚒" to "Fire Engine|firetruck",
        "🚚" to "Delivery Truck|shipping",
        "🚜" to "Tractor|farm",
        "🏍️" to "Motorcycle|bike",
        "🛵" to "Motor Scooter|vespa",
        "🚲" to "Bicycle|cycle",
        "🛴" to "Kick Scooter|ride",
        "🚄" to "High-Speed Train|shinkansen",
        "🚅" to "Bullet Train|rail",
        "🚇" to "Metro|subway",
        "✈️" to "Airplane|flight travel",
        "🛫" to "Airplane Departure|takeoff",
        "🛬" to "Airplane Arrival|landing",
        "🚀" to "Rocket|launch space ship",
        "🛸" to "Flying Saucer|ufo",
        "🚁" to "Helicopter|chopper",
        "⛵" to "Sailboat|sea",
        "🚢" to "Ship|cruise",
        "⚓" to "Anchor|navy port",
        "⛽" to "Fuel Pump|gas station",
        "🚦" to "Traffic Light|signal",
        "🗺️" to "World Map|geography",
        "🧭" to "Compass|direction north",
        "🏔️" to "Snow Mountain|alps peak",
        "⛰️" to "Mountain|hike",
        "🌋" to "Volcano|lava",
        "🏕️" to "Camping|tent outdoor",
        "🏖️" to "Beach Umbrella|vacation",
        "🏝️" to "Desert Island|tropical",
        "🏜️" to "Desert|sand",
        "🏟️" to "Stadium|arena",
        "🏠" to "House|home",
        "🏡" to "House Garden|home",
        "🏢" to "Office Building|work",
        "🏥" to "Hospital|health",
        "🏦" to "Bank|money",
        "🏨" to "Hotel|stay",
        "🕌" to "Mosque|masjid islam",
        "⛪" to "Church|chapel",
        "🛕" to "Hindu Temple|temple",
        "⛩️" to "Shinto Shrine|torii japan",
        "🗼" to "Tokyo Tower|japan",
        "🗽" to "Statue of Liberty|ny usa",
        "🌉" to "Bridge at Night|city",
        "🌃" to "Night with Stars|skyline",
        "🌆" to "Cityscape Dusk|sunset",
        "🌅" to "Sunrise|morning",
        "🌍" to "Globe Europe Africa|earth world",
        "🌎" to "Globe Americas|earth world",
        "🌏" to "Globe Asia Australia|earth world",
    )

    add(
        "Activities",
        "⚽" to "Soccer Ball|football",
        "🏀" to "Basketball|hoops",
        "🏈" to "American Football|nfl",
        "⚾" to "Baseball|sport",
        "🎾" to "Tennis|racket",
        "🏐" to "Volleyball|sport",
        "🏉" to "Rugby|sport",
        "🎱" to "Pool 8 Ball|billiards",
        "🏓" to "Ping Pong|table tennis",
        "🏸" to "Badminton|shuttlecock",
        "🥊" to "Boxing Glove|fight",
        "🥋" to "Martial Arts|karate judo",
        "⛳" to "Flag in Hole|golf",
        "🏹" to "Bow and Arrow|archery",
        "🎣" to "Fishing Pole|fish",
        "🎿" to "Skis|snow winter",
        "🛹" to "Skateboard|skate",
        "🏆" to "Trophy|winner cup award",
        "🥇" to "1st Place Medal|gold win",
        "🥈" to "2nd Place Medal|silver",
        "🥉" to "3rd Place Medal|bronze",
        "🏅" to "Sports Medal|award",
        "🎖️" to "Military Medal|honor",
        "🎯" to "Bullseye|target dart goal",
        "🎮" to "Video Game|controller gaming",
        "🕹️" to "Joystick|arcade retro",
        "🎲" to "Game Die|dice random",
        "🧩" to "Puzzle Piece|jigsaw",
        "♟️" to "Chess Pawn|strategy",
        "🎨" to "Artist Palette|paint design art",
        "🎬" to "Clapper Board|movie film cinema",
        "🎤" to "Microphone|sing karaoke",
        "🎧" to "Headphone|music audio",
        "🎼" to "Musical Score|notes",
        "🎹" to "Musical Keyboard|piano",
        "🥁" to "Drum|beat rhythm",
        "🎸" to "Guitar|rock music",
        "🎺" to "Trumpet|jazz brass",
        "🎻" to "Violin|classical",
        "🎉" to "Party Popper|tada celebrate",
        "🎊" to "Confetti Ball|party",
        "🎈" to "Balloon|birthday",
        "🎁" to "Wrapped Gift|present",
        "🎀" to "Ribbon|bow",
        "🎆" to "Fireworks|new year",
        "🎇" to "Sparkler|celebration",
        "✨" to "Sparkles|magic shine clean",
        "🎄" to "Christmas Tree|holiday",
        "🎃" to "Jack-O-Lantern|halloween",
    )

    add(
        "Objects & Tech",
        "📱" to "Mobile Phone|smartphone android",
        "📲" to "Phone Arrow|call transfer",
        "☎️" to "Telephone|phone",
        "💻" to "Laptop|computer pc mac",
        "🖥️" to "Desktop Computer|monitor screen",
        "🖨️" to "Printer|print",
        "⌨️" to "Keyboard|type input",
        "🖱️" to "Computer Mouse|click",
        "💽" to "Computer Disk|minidisc",
        "💾" to "Floppy Disk|save storage",
        "💿" to "Optical Disk|cd",
        "📀" to "DVD|disc",
        "🧮" to "Abacus|math count",
        "🎥" to "Movie Camera|video record",
        "📷" to "Camera|photo snap",
        "📸" to "Camera Flash|photo",
        "📹" to "Video Camera|camcorder",
        "📺" to "Television|tv crt",
        "📻" to "Radio|fm broadcast",
        "🎙️" to "Studio Microphone|podcast",
        "🧭" to "Compass|navigate",
        "⏱️" to "Stopwatch|timer",
        "⏲️" to "Timer Clock|countdown",
        "⏰" to "Alarm Clock|wake up",
        "🕰️" to "Mantelpiece Clock|time",
        "⌛" to "Hourglass Done|sand time",
        "⏳" to "Hourglass Flowing|wait loading",
        "📡" to "Satellite Antenna|signal wifi",
        "🔋" to "Battery|power charge",
        "🪫" to "Low Battery|empty charge",
        "🔌" to "Electric Plug|power cable",
        "💡" to "Light Bulb|idea bright",
        "🔦" to "Flashlight|torch",
        "🕯️" to "Candle|flame light",
        "💎" to "Gem Stone|diamond crystal",
        "💰" to "Money Bag|cash rich",
        "💵" to "Dollar Banknote|money usd",
        "💳" to "Credit Card|pay nfc",
        "🧾" to "Receipt|bill",
        "📈" to "Chart Increasing|stonks graph up",
        "📉" to "Chart Decreasing|graph down",
        "📊" to "Bar Chart|stats analytics",
        "📋" to "Clipboard|paste list",
        "📌" to "Pushpin|pin",
        "📎" to "Paperclip|attach",
        "✂️" to "Scissors|cut",
        "✏️" to "Pencil|edit draw",
        "✒️" to "Black Nib|pen write",
        "🖌️" to "Paintbrush|art",
        "📝" to "Memo|note write",
        "📁" to "File Folder|directory",
        "📂" to "Open Folder|files",
        "📅" to "Calendar|date schedule",
        "📆" to "Tear-Off Calendar|date",
        "📚" to "Books|library read study",
        "📖" to "Open Book|read",
        "🔖" to "Bookmark|save",
        "🏷️" to "Label|tag price",
        "📦" to "Package|box delivery",
        "✉️" to "Envelope|mail email",
        "📧" to "E-Mail|inbox",
        "🔔" to "Bell|notification alert",
        "🔕" to "Bell Slashed|mute silent",
        "🔊" to "Speaker High|volume sound",
        "🔉" to "Speaker Medium|volume",
        "🔈" to "Speaker Low|volume",
        "🔇" to "Muted Speaker|silent",
        "🔒" to "Locked|security private",
        "🔓" to "Unlocked|open security",
        "🔐" to "Locked With Key|encrypted",
        "🔑" to "Key|password access",
        "🗝️" to "Old Key|secret",
        "🔨" to "Hammer|build tool",
        "🪓" to "Axe|chop",
        "🔧" to "Wrench|fix settings",
        "🪛" to "Screwdriver|repair",
        "🔩" to "Nut and Bolt|hardware",
        "⚙️" to "Gear|settings config",
        "🛠️" to "Hammer Wrench|tools dev",
        "🧲" to "Magnet|attract",
        "🧪" to "Test Tube|lab science",
        "🧬" to "DNA|genetics bio",
        "🔬" to "Microscope|research",
        "🔭" to "Telescope|astronomy",
        "💊" to "Pill|medicine",
        "🩹" to "Adhesive Bandage|heal",
        "🩺" to "Stethoscope|doctor",
        "🛡️" to "Shield|protect defense security",
        "⚔️" to "Crossed Swords|battle",
        "🔮" to "Crystal Ball|future magic",
        "🪄" to "Magic Wand|wizard",
        "🪞" to "Mirror|glass reflect",
        "🪟" to "Window|glass view",
        "🚪" to "Door|exit enter",
        "🛏️" to "Bed|sleep rest",
        "🪑" to "Chair|sit",
        "🗑️" to "Wastebasket|trash delete",
    )

    add(
        "Symbols & Hearts",
        "❤️" to "Red Heart|love",
        "🩷" to "Pink Heart|love cute",
        "🧡" to "Orange Heart|love",
        "💛" to "Yellow Heart|love",
        "💚" to "Green Heart|love",
        "🩵" to "Light Blue Heart|love",
        "💙" to "Blue Heart|love",
        "💜" to "Purple Heart|love",
        "🖤" to "Black Heart|dark love",
        "🩶" to "Grey Heart|neutral",
        "🤍" to "White Heart|pure",
        "🤎" to "Brown Heart|love",
        "💔" to "Broken Heart|sad",
        "❤️‍🔥" to "Heart on Fire|passion zwj",
        "❤️‍🩹" to "Mending Heart|heal zwj",
        "💕" to "Two Hearts|love",
        "💞" to "Revolving Hearts|love",
        "💓" to "Beating Heart|pulse",
        "💗" to "Growing Heart|love",
        "💖" to "Sparkling Heart|love",
        "💘" to "Heart Arrow|cupid",
        "💝" to "Heart Ribbon|gift",
        "💯" to "Hundred Points|100 perfect score",
        "💢" to "Anger Symbol|mad comic",
        "💥" to "Collision|boom bang",
        "💫" to "Dizzy|star shoot",
        "💦" to "Sweat Droplets|water",
        "💨" to "Dashing Away|fast wind",
        "💬" to "Speech Balloon|chat message",
        "💭" to "Thought Balloon|think",
        "💤" to "ZZZ|sleep",
        "✅" to "Check Mark Button|done ok yes",
        "❌" to "Cross Mark|no wrong error",
        "❎" to "Cross Mark Button|cancel",
        "☑️" to "Check Box|tick",
        "✔️" to "Check Mark|ok",
        "➕" to "Plus|add",
        "➖" to "Minus|subtract",
        "✖️" to "Multiply|times",
        "➗" to "Divide|math",
        "♾️" to "Infinity|forever loop",
        "‼️" to "Double Exclamation|urgent",
        "⁉️" to "Exclamation Question|what",
        "❓" to "Question Mark|help",
        "❗" to "Exclamation Mark|alert",
        "⚠️" to "Warning|caution danger",
        "🚫" to "Prohibited|ban no",
        "⛔" to "No Entry|stop",
        "♻️" to "Recycling|green eco",
        "⚡" to "High Voltage|bolt power",
        "🔆" to "Bright Button|brightness high",
        "🔅" to "Dim Button|brightness low",
        "📶" to "Antenna Bars|signal 5g",
        "🛜" to "Wireless|wifi signal",
        "▶️" to "Play Button|media",
        "⏸️" to "Pause Button|media",
        "⏹️" to "Stop Button|media",
        "⏭️" to "Next Track|skip",
        "⏮️" to "Previous Track|back",
        "🔀" to "Shuffle Tracks|random",
        "🔁" to "Repeat|loop",
        "🔄" to "Counterclockwise Arrows|sync refresh",
        "⬆️" to "Up Arrow|north",
        "⬇️" to "Down Arrow|south",
        "⬅️" to "Left Arrow|west",
        "➡️" to "Right Arrow|east",
        "🔴" to "Red Circle|dot",
        "🟠" to "Orange Circle|dot",
        "🟡" to "Yellow Circle|dot",
        "🟢" to "Green Circle|dot",
        "🔵" to "Blue Circle|dot",
        "🟣" to "Purple Circle|dot",
        "⚫" to "Black Circle|dot",
        "⚪" to "White Circle|dot",
        "🟥" to "Red Square|block",
        "🟧" to "Orange Square|block",
        "🟨" to "Yellow Square|block",
        "🟩" to "Green Square|block",
        "🟦" to "Blue Square|block",
        "🟪" to "Purple Square|block",
        "⬛" to "Black Large Square|block",
        "⬜" to "White Large Square|block",
        "🔷" to "Large Blue Diamond|shape",
        "🔶" to "Large Orange Diamond|shape",
        "🎵" to "Musical Note|song",
        "🎶" to "Musical Notes|melody",
        "©️" to "Copyright|legal",
        "®️" to "Registered|brand",
        "™️" to "Trade Mark|tm",
        "🆔" to "ID Button|identity",
        "🆕" to "NEW Button|fresh",
        "🆗" to "OK Button|good",
        "🆘" to "SOS Button|help emergency",
        "🆙" to "UP Button|level",
        "🆚" to "VS Button|versus",
        "0️⃣" to "Keycap 0|zero",
        "1️⃣" to "Keycap 1|one",
        "2️⃣" to "Keycap 2|two",
        "3️⃣" to "Keycap 3|three",
        "4️⃣" to "Keycap 4|four",
        "5️⃣" to "Keycap 5|five",
        "6️⃣" to "Keycap 6|six",
        "7️⃣" to "Keycap 7|seven",
        "8️⃣" to "Keycap 8|eight",
        "9️⃣" to "Keycap 9|nine",
        "🔟" to "Keycap 10|ten",
    )

    add(
        "Flags",
        "🇮🇩" to "Indonesia|id flag merah putih",
        "🇲🇾" to "Malaysia|my flag",
        "🇸🇬" to "Singapore|sg flag",
        "🇹🇭" to "Thailand|th flag",
        "🇻🇳" to "Vietnam|vn flag",
        "🇵🇭" to "Philippines|ph flag",
        "🇯🇵" to "Japan|jp flag",
        "🇰🇷" to "South Korea|kr flag",
        "🇨🇳" to "China|cn flag",
        "🇹🇼" to "Taiwan|tw flag",
        "🇮🇳" to "India|in flag",
        "🇦🇺" to "Australia|au flag",
        "🇳🇿" to "New Zealand|nz flag",
        "🇺🇸" to "United States|us usa flag",
        "🇬🇧" to "United Kingdom|uk gb flag",
        "🇨🇦" to "Canada|ca flag",
        "🇩🇪" to "Germany|de flag",
        "🇫🇷" to "France|fr flag",
        "🇮🇹" to "Italy|it flag",
        "🇪🇸" to "Spain|es flag",
        "🇳🇱" to "Netherlands|nl flag",
        "🇸🇪" to "Sweden|se flag",
        "🇨🇭" to "Switzerland|ch flag",
        "🇧🇷" to "Brazil|br flag",
        "🇲🇽" to "Mexico|mx flag",
        "🇦🇷" to "Argentina|ar flag",
        "🇸🇦" to "Saudi Arabia|sa flag",
        "🇦🇪" to "UAE|ae dubai flag",
        "🇹🇷" to "Turkey|tr flag",
        "🇵🇸" to "Palestine|ps flag",
        "🇺🇦" to "Ukraine|ua flag",
        "🇪🇺" to "European Union|eu flag",
        "🏁" to "Chequered Flag|race finish",
        "🚩" to "Triangular Flag|red flag",
        "🏳️" to "White Flag|surrender",
        "🏴" to "Black Flag|flag",
        "🏴‍☠️" to "Pirate Flag|jolly roger zwj",
        "🏳️‍🌈" to "Rainbow Flag|pride zwj",
    )

    add(
        "Unicode 15–17",
        "🫩" to "Face with Bags Under Eyes|tired u16",
        "🫆" to "Fingerprint|biometric u16",
        "🪾" to "Leafless Tree|winter u16",
        "🫜" to "Root Vegetable|radish u16",
        "🪉" to "Harp|music u16",
        "🪏" to "Shovel|dig u16",
        "🫟" to "Splatter|paint ink u16",
        "🙂‍↔️" to "Head Shaking Horizontally|no zwj u15.1",
        "🙂‍↕️" to "Head Shaking Vertically|yes zwj u15.1",
        "🍄‍🟫" to "Brown Mushroom|fungi zwj u15.1",
        "⛓️‍💥" to "Broken Chain|free zwj u15.1",
        "🪼" to "Jellyfish|ocean u15",
        "🪽" to "Wing|angel fly u15",
        "🪻" to "Hyacinth|flower u15",
        "🪭" to "Folding Hand Fan|cool u15",
        "🪈" to "Flute|music u15",
        "🪩" to "Mirror Ball|disco u14",
        "🫧" to "Bubbles|soap u14",
    )

    return list
}

private fun buildSymbolCatalog(): List<GlyphEntry> {
    val list = ArrayList<GlyphEntry>(600)
    fun addBlock(cat: String, chars: String) {
        var i = 0
        while (i < chars.length) {
            val cp = chars.codePointAt(i)
            val s = String(Character.toChars(cp))
            i += Character.charCount(cp)
            if (s.isBlank()) continue
            val uName = Character.getName(cp)?.lowercase()?.replace('_', ' ')
                ?.replaceFirstChar { it.uppercase() } ?: "Symbol"
            list.add(GlyphEntry(s, uName, "$cat $uName", cat, isEmoji = false))
        }
    }

    addBlock("Basic Latin", "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789")
    addBlock("Punctuation", "!\"#%&'()*,-./:;?@[\\]_`{|}~¡¢£¤¥¦§¨©ª«¬®¯°±´µ¶·¸¹º»¿—–…‹›„“”‘’•†‡‰′″№™")
    addBlock("Latin Extended", "ÀÁÂÃÄÅÆÇÈÉÊËÌÍÎÏÐÑÒÓÔÕÖØÙÚÛÜÝÞßàáâãäåæçèéêëìíîïðñòóôõöøùúûüýþÿĀāĂăĄąĆćĈĉČčĎďĐđĒēĔĕĖėĘęĚěĞğĪīĮįİıŁłŃńŇňŌōŐőŒœŔŕŘřŚśŞşŠšŢţŤťŪūŮůŰűŹźŻżŽž")
    addBlock("Currency", "$€£¥¢₹₽₩₪₫฿₿₴₦₱₡₲₵₺₼₾ƒ¤")
    addBlock("Math & Logic", "+−×÷=≠≈≡≤≥<>±∓∞√∛∜∑∏∫∬∮∂∆∇∈∉∋⊂⊃⊆⊇∪∩∧∨¬⇒⇔∀∃∄∅∴∵∶∷∼≃≅∝∠⊥∥°′″")
    addBlock("Arrows", "←↑→↓↔↕↖↗↘↙⇐⇑⇒⇓⇔⇕↺↻⇜⇝⇠⇡⇢⇣⇤⇥⇦⇧⇨⇩⇪➔➜➝➞➟➠➡➢➣➤➥➦➧➨↩↪⤴⤵⤶⤷")
    addBlock("Geometric", "■□▪▫▬▭▮▯▲△▴▵▶▷▸▹►▻▼▽▾▿◀◁◂◃◄◅◆◇◈◉◊○◌◍◎●◐◑◒◓◔◕◖◗★☆✦✧✩✪✫✬✭✮✯✰❖⬟⬠⬡⬢")
    addBlock("Box & Blocks", "─━│┃┌┍┎┏┐┑┒┓└┕┖┗┘┙┚┛├┝┞┟┠┡┢┣┤┥┦┧┨┩┪┫┬┭┮┯┰┱┲┳┴┵┶┷┸┹┺┻┼┿╂╋═║╔╗╚╝╠╣╦╩╬▀▁▂▃▄▅▆▇█▉▊▋▌▍▎▏░▒▓")
    addBlock("Dingbats & UI", "✓✔✕✖✗✘✚✛✜✝✞✟✠✡✢✣✤✥✱✲✳✴✵✶✷✸✹✺✻✼✽✾✿❀❁❂❃❄❅❆❇❈❉❊❋⌘⌥⇧⌃⌫⌦⏎⎋⏏⏮⏯⏭⏪⏩⏫⏬")
    addBlock("Super & Frac", "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿ₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎½⅓⅔¼¾⅕⅖⅗⅘⅙⅚⅛⅜⅝⅞")
    addBlock("Greek", "ΑΒΓΔΕΖΗΘΙΚΛΜΝΞΟΠΡΣΤΥΦΧΨΩαβγδεζηθικλμνξοπρστυφχψω")
    addBlock("Cyrillic", "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя")
    addBlock("Global Scripts", "ابتثجحخدذرزسشصضطظعغفقكلمنهويあいうえおかきくけこアイウエオ漢字가나다라마바사अआइईउऊकखगघกขคฆงจฉชאבגדהוזחטי")
    return list
}

/**
 * Full searchable Android Emoji & Unicode Symbol Explorer rendered with the active/preview
 * `uiTypeface` and `emojiTypeface` (zero mockups; live `Paint.hasGlyph()` coverage).
 */
@Composable
fun EmojiSymbolExplorer(
    uiTypeface: Typeface,
    emojiTypeface: Typeface,
    fontScale: Float,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Emojis, 1 = Symbols & Scripts
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var inspected by remember { mutableStateOf<GlyphEntry?>(null) }

    val allEmojis = remember { buildEmojiCatalog() }
    val allSymbols = remember { buildSymbolCatalog() }

    val activeSource = if (activeTab == 0) allEmojis else allSymbols
    val categories = remember(activeTab) {
        listOf("All") + activeSource.map { it.category }.distinct()
    }
    val effectiveCat = if (selectedCategory in categories) selectedCategory else "All"

    val activeTypeface = if (activeTab == 0) emojiTypeface else uiTypeface
    val activeFontFamily = remember(activeTypeface) { FontFamily(activeTypeface) }

    val paint = remember(activeTypeface) { Paint().apply { typeface = activeTypeface } }

    val filtered = remember(activeTab, effectiveCat, query) {
        val q = query.trim().lowercase()
        activeSource.filter { entry ->
            val catOk = effectiveCat == "All" || entry.category == effectiveCat
            if (!catOk) return@filter false
            if (q.isEmpty()) return@filter true
            entry.glyph.contains(q, ignoreCase = true) ||
                entry.name.lowercase().contains(q) ||
                entry.keywords.lowercase().contains(q) ||
                entry.category.lowercase().contains(q) ||
                codepointsLabel(entry.glyph).lowercase().contains(q)
        }
    }

    val supportedCount = remember(filtered, paint) {
        filtered.count { paint.hasGlyph(it.glyph) }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Tab switcher + live glyph coverage badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExplorerTabPill(
                label = "Emojis (${allEmojis.size})",
                icon = Icons.Rounded.EmojiEmotions,
                selected = activeTab == 0,
                onClick = {
                    activeTab = 0
                    selectedCategory = "All"
                    inspected = null
                },
                modifier = Modifier.weight(1f),
            )
            ExplorerTabPill(
                label = "Symbols (${allSymbols.size})",
                icon = Icons.Rounded.Translate,
                selected = activeTab == 1,
                onClick = {
                    activeTab = 1
                    selectedCategory = "All"
                    inspected = null
                },
                modifier = Modifier.weight(1f),
            )
        }

        // Instant Search Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = cs.surfaceContainerHigh,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = if (activeTab == 0) {
                                "Search emoji by name, keyword, or U+code..."
                            } else {
                                "Search symbol, script, math, arrow, or U+code..."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = cs.onSurface,
                            fontSize = 14.sp,
                        ),
                        cursorBrush = SolidColor(cs.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { query = "" },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = if (supportedCount == filtered.size && filtered.isNotEmpty()) {
                        cs.primaryContainer
                    } else {
                        cs.surfaceContainerHighest
                    },
                ) {
                    Text(
                        text = "$supportedCount/${filtered.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // Category filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = effectiveCat == cat,
                    onClick = { selectedCategory = cat },
                    label = {
                        Text(
                            text = cat,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                )
            }
        }

        // Inspected detail banner (when user taps any emoji or symbol)
        inspected?.let { entry ->
            val hasGlyph = remember(entry, paint) { paint.hasGlyph(entry.glyph) }
            val cpText = remember(entry) { codepointsLabel(entry.glyph) }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = cs.secondaryContainer.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cs.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = entry.glyph,
                            fontSize = if (entry.isEmoji) 34.sp else (28f * fontScale.coerceIn(0.85f, 1.35f)).sp,
                            fontFamily = activeFontFamily,
                            color = cs.onSurface,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$cpText · ${entry.category}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSecondaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Icon(
                                imageVector = if (hasGlyph) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (hasGlyph) cs.primary else cs.error,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = if (hasGlyph) "Rendered by active font" else "Missing glyph in pack (fallback)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasGlyph) cs.primary else cs.error,
                            )
                        }
                    }
                    IconButton(onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("glyph", entry.glyph))
                        Toast.makeText(ctx, "Copied ${entry.glyph}", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy glyph")
                    }
                    IconButton(onClick = { inspected = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close inspector")
                    }
                }
            }
        }

        // Responsive fast grid
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = if (activeTab == 0) 48.dp else 44.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (filtered.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No matching glyphs for \"$query\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(filtered, key = { "${it.category}_${it.glyph}_${it.name}" }) { entry ->
                    val hasGlyph = remember(entry.glyph, paint) { paint.hasGlyph(entry.glyph) }
                    val isSelected = inspected == entry
                    Surface(
                        modifier = Modifier
                            .height(if (activeTab == 0) 48.dp else 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { inspected = entry },
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isSelected -> cs.primaryContainer
                            !hasGlyph -> cs.errorContainer.copy(alpha = 0.45f)
                            else -> cs.surfaceContainer
                        },
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, cs.primary)
                        } else if (!hasGlyph) {
                            BorderStroke(1.dp, cs.error.copy(alpha = 0.5f))
                        } else {
                            BorderStroke(0.5.dp, cs.outlineVariant.copy(alpha = 0.35f))
                        },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = entry.glyph,
                                fontSize = if (entry.isEmoji) {
                                    24.sp
                                } else {
                                    (18f * fontScale.coerceIn(0.85f, 1.35f)).sp
                                },
                                fontFamily = activeFontFamily,
                                textAlign = TextAlign.Center,
                                color = if (!hasGlyph) cs.onErrorContainer else cs.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExplorerTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) cs.primaryContainer else cs.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) cs.primary else cs.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
