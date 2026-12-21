package com.siduri.app.ui

/** A font bundled in assets/siddur/fonts (generated list; keep in sync with fonts.css). */
data class FontDef(val family: String, val label: String, val category: String, val file: String)

val BUNDLED_FONTS = listOf(
    FontDef("Ezra SIL", "עזרא SIL", "כמו בתפילון", "EzraSIL.ttf"),
    FontDef("Hadasim CLM", "הדסים", "כמו בתפילון", "HadasimCLM-Regular.otf"),
    FontDef("Shofar", "שופר", "כמו בתפילון", "ShofarRegular.ttf"),
    FontDef("Alef", "אלף", "כמו בתפילון", "Alef-Regular.ttf"),
    FontDef("Frank Ruhl Libre", "פרנק רוהל", "קלאסי", "FrankRuhlLibre.ttf"),
    FontDef("Frank Ruehl CLM", "פרנק ריהל (CLM)", "קלאסי", "FrankRuehlCLM-Medium.otf"),
    FontDef("David Libre", "דוד", "קלאסי", "DavidLibre-Regular.ttf"),
    FontDef("David CLM", "דוד (CLM)", "קלאסי", "DavidCLM-Medium.otf"),
    FontDef("Keter YG", "כתר", "קלאסי", "KeterYG-Medium.ttf"),
    FontDef("Noto Serif Hebrew", "נוטו סריף", "קלאסי", "NotoSerifHebrew.ttf"),
    FontDef("Bellefair", "בלפייר", "קלאסי", "Bellefair.ttf"),
    FontDef("Rubik", "רוביק", "מודרני", "Rubik.ttf"),
    FontDef("Heebo", "חפו", "מודרני", "Heebo.ttf"),
    FontDef("Assistant", "אסיסטנט", "מודרני", "Assistant.ttf"),
    FontDef("Noto Sans Hebrew", "נוטו סאנס", "מודרני", "NotoSansHebrew.ttf"),
    FontDef("Varela Round", "ורלה מעוגל", "מודרני", "VarelaRound.ttf"),
    FontDef("Simple CLM", "סימפל", "מודרני", "SimpleCLM-Medium.ttf"),
    FontDef("Miriam CLM", "מרים", "מודרני", "MiriamCLM-Book.otf"),
    FontDef("Miriam Libre", "מרים ליברה", "מודרני", "MiriamLibre.ttf"),
    FontDef("Nachlieli CLM", "נחליאלי", "מודרני", "NachlieliCLM-Light.otf"),
    FontDef("Aharoni CLM", "אהרוני", "מודרני", "AharoniCLM-Book.otf"),
    FontDef("Noto Rashi Hebrew", "כתב רש״י", "מיוחד", "NotoRashiHebrew.ttf"),
    FontDef("Stam Ashkenaz CLM", "סת״ם אשכנזי", "מיוחד", "StamAshkenazCLM.ttf"),
    FontDef("Stam Sefarad CLM", "סת״ם ספרדי", "מיוחד", "StamSefaradCLM.ttf"),
)
