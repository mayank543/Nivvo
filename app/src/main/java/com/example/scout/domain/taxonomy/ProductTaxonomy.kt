package com.example.scout.domain.taxonomy

/**
 * Top-level product domains modeled as a clean hierarchy instead of flat regex lists.
 *
 * Fashion
 * ├── Men's Fashion (Clothing, Footwear, Accessories)
 * ├── Women's Fashion (Clothing, Footwear, Accessories)
 * └── Kids' Fashion (Clothing, Footwear)
 * Personal Care (Grooming, Skincare & Dermatology, Haircare, Fragrances)
 * Beauty (Makeup & Cosmetics)
 * Electronics
 * Home Appliances
 * Groceries
 */
enum class ProductDomain(val label: String) {
    FASHION("Fashion"),
    PERSONAL_CARE("Personal Care"),
    BEAUTY("Beauty"),
    ELECTRONICS("Electronics"),
    HOME_APPLIANCES("Home Appliances"),
    GROCERIES("Groceries"),
    UNKNOWN("Uncategorized")
}

enum class DealGender(val label: String) {
    MEN("Men's"),
    WOMEN("Women's"),
    KIDS("Kids'"),
    UNISEX("Unisex"),
    UNKNOWN("Unspecified")
}

data class TaxonomyNode(
    val domain: ProductDomain,
    val group: String,
    val subcategory: String,
    val genderHint: DealGender = DealGender.UNKNOWN,
    val isAllowedByDefault: Boolean
) {
    val path: String
        get() = listOf(domain.label, group, subcategory)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" > ")
}

object ProductTaxonomy {

    private data class ClassificationRule(
        val domain: ProductDomain,
        val group: String,
        val subcategory: String,
        val keywords: Regex,
        val forcedGender: DealGender = DealGender.UNKNOWN,
        val allowedByDefault: Boolean = false
    )

    private val MENS_SIGNAL = Regex("""\b(men|men's|mens|male)\b""", RegexOption.IGNORE_CASE)
    private val WOMENS_SIGNAL = Regex("""\b(women|women's|womens|woman|woman's|womans|womenswear|ladies|girls?|female|maternity|bridal)\b""", RegexOption.IGNORE_CASE)
    private val KIDS_SIGNAL = Regex("""\b(kids|kid's|boys?|baby|infant|toddler|newborn|junior)\b""", RegexOption.IGNORE_CASE)

    private val WOMENS_ONLY_BRANDS = Regex(
        """\b(clovia|zivame|enamor|amante|soie|biba|libas|aurelia|anouk|sangria|urbanic|savana|global\s+desi|w\s+for\s+woman)\b""",
        RegexOption.IGNORE_CASE
    )
    private val BEAUTY_BRANDS = Regex(
        """\b(lakme|maybelline|swiss\s+beauty|sugar\s+cosmetics|kay\s+beauty|nyx|renee|mac\s+cosmetics|faces\s+canada)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Ordered most-specific first so subcategories like "T-Shirts", "Sweatpants", "Nightwear",
     * and "Water Heaters" win before broader labels.
     */
    private val RULES: List<ClassificationRule> = listOf(
        // --- Kids' Fashion ---
        ClassificationRule(
            ProductDomain.FASHION, "Kids' Fashion", "Baby Care",
            Regex("""\b(diapers?|pampers|stroller|pram|baby\s+wipes|romper|onesie)\b""", RegexOption.IGNORE_CASE),
            forcedGender = DealGender.KIDS, allowedByDefault = false
        ),

        // --- Women's Fashion (specific garments & brands) ---
        ClassificationRule(
            ProductDomain.FASHION, "Women's Fashion", "Ethnicwear",
            Regex("""\b(saree|sari|kurti|anarkali|kurta\s+set\s+for\s+women|lehenga|salwar|dupatta|palazzo)\b""", RegexOption.IGNORE_CASE),
            forcedGender = DealGender.WOMEN, allowedByDefault = false
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Women's Fashion", "Lingerie & Nightwear",
            Regex("""\b(bra|sports\s+bra|lingerie|bikini|panty|panties|camisole|shapewear|nighty|nightwear)\b""", RegexOption.IGNORE_CASE),
            forcedGender = DealGender.WOMEN, allowedByDefault = false
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Women's Fashion", "Clothing",
            Regex("""\b(blouse|leggings?|jeggings?|crop\s+top|skirt|tunic|stole)\b""", RegexOption.IGNORE_CASE),
            forcedGender = DealGender.WOMEN, allowedByDefault = false
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Women's Fashion", "Footwear",
            Regex("""\b(heels|stilettos?|wedges|ballerinas?)\b""", RegexOption.IGNORE_CASE),
            forcedGender = DealGender.WOMEN, allowedByDefault = false
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Women's Fashion", "Accessories",
            Regex("""\b(bangles?|earrings?|necklace|handbag|clutch|mangalsutra)\b""", RegexOption.IGNORE_CASE),
            forcedGender = DealGender.WOMEN, allowedByDefault = false
        ),

        // --- Beauty (Makeup & Cosmetics) ---
        ClassificationRule(
            ProductDomain.BEAUTY, "Makeup", "Cosmetics",
            Regex("""\b(lipstick|mascara|eyeliner|kajal|foundation|concealer|blush|highlighter|eyeshadow|lip\s+gloss|nail\s+polish)\b""", RegexOption.IGNORE_CASE),
            forcedGender = DealGender.WOMEN, allowedByDefault = false
        ),

        // --- Personal Care (Men's grooming, dermatology, haircare, fragrances) ---
        ClassificationRule(
            ProductDomain.PERSONAL_CARE, "Skincare", "Face Wash & Cleansers",
            Regex("""\b(face\s*wash|facewash|cleansers?|micellar)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.PERSONAL_CARE, "Skincare", "Sunscreen & Actives",
            Regex("""\b(sunscreens?|spf\s*\d*|serums?|toners?|exfoliators?|niacinamide|salicylic|retinol|hyaluronic|glycolic|benzoyl|azelaic|adapalene|dermat(?:ologist)?|acne|pimple)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.PERSONAL_CARE, "Skincare", "Moisturizers & Creams",
            Regex("""\b(moisturizers?|moisturisers?|skincare|skin\s*care|lip\s*balm|eye\s*cream|face\s*cream|night\s*cream|day\s*cream|hand\s*cream|body\s*cream|gel\s*cream|barrier\s*cream|repair\s*cream|cold\s*cream|body\s*lotion|face\s*lotion|scrubs?)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.PERSONAL_CARE, "Haircare", "Shampoo & Styling",
            Regex("""\b(shampoo|conditioner|dandruff|ketoconazole|minoxidil|hair\s*oil|hair\s*serum|hair\s*wax|hair\s*clay|hair\s*gel|pomade)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.PERSONAL_CARE, "Grooming", "Beard & Shaving",
            Regex("""\b(beard|trimmers?|razors?|shaving|shave|aftershave|grooming)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.PERSONAL_CARE, "Body Care", "Bath & Body",
            Regex("""\b(body\s*wash|shower\s*gel|bath\s*soap|cleansing\s*oil|body\s*oil|underarm|roll[- ]?on)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.PERSONAL_CARE, "Fragrances", "Perfumes & Deos",
            Regex("""\b(perfumes?|colognes?|edp|edt|fragrances?|deodorants?|deo|body\s*spray)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),

        // --- Fashion (Men's / Unisex Clothing, Footwear, Accessories) ---
        ClassificationRule(
            ProductDomain.FASHION, "Clothing", "T-Shirts",
            Regex("""\b(t-?shirts?|tees?|polos?)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Clothing", "Shirts",
            Regex("""\b(shirts?|oxford|flannel|overshirts?)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Clothing", "Sweatpants & Joggers",
            Regex("""\b(sweatpants?|joggers?|track\s*pants?|lowers?)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Clothing", "Jeans & Denim",
            Regex("""\b(jeans?|denim)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Clothing", "Trousers & Shorts",
            Regex("""\b(trousers?|pants?|chinos?|cargos?|shorts?)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Clothing", "Outerwear",
            Regex("""\b(jackets?|hoodies?|sweatshirts?|blazers?|coats?|suits?|sweaters?|cardigans?|windcheaters?|pullovers?)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Clothing", "Ethnicwear",
            Regex("""\bkurtas?\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Clothing", "Innerwear & Socks",
            Regex("""\b(vests?|boxers?|briefs?|innerwear|underwear|socks?)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Footwear", "Shoes & Sneakers",
            Regex("""\b(shoes?|sneakers?|loafers?|boots?|sandals?|sliders?|slippers?|footwear|derby|brogues?)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Accessories", "Watches & Carry",
            Regex("""\b(watch(?:es)?|belts?|wallets?|backpacks?|sunglasses|caps?|hats?|ties?|cufflinks?|sling\s+bag|messenger\s+bag|laptop\s+bag|duffel\s+bag)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),
        ClassificationRule(
            ProductDomain.FASHION, "Clothing", "Apparel",
            Regex("""\b(activewear|topwear|bottomwear|outerwear|apparel|clothing|fashion)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = true
        ),

        // --- Non-target Domains (Home Appliances, Electronics, Groceries) ---
        ClassificationRule(
            ProductDomain.HOME_APPLIANCES, "Climate & Heating", "Water Heaters & ACs",
            Regex("""\b(geyser|geezer|geizer|water\s*heater|air\s+conditioner|cooler|ceiling\s+fan|air\s+purifier)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = false
        ),
        ClassificationRule(
            ProductDomain.HOME_APPLIANCES, "Large & Kitchen", "Appliances",
            Regex("""\b(refrigerator|fridge|washing\s+machine|dishwasher|microwave|oven|mixer|grinder|juicer|blender|induction|stove|gas\s+burner|chimney|vacuum\s+cleaner|steam\s+iron|iron\s+box|pressure\s+cooker|cookware|tawa|kadai)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = false
        ),
        ClassificationRule(
            ProductDomain.ELECTRONICS, "Home & Personal", "Electronics",
            Regex("""\b(tv|television|smart\s+tv|led\s+tv|laptop|tablet|smartphone|mobile|earbuds?|headphones?|speaker|soundbar|power\s+bank|charger|monitor|keyboard|mouse)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = false
        ),
        ClassificationRule(
            ProductDomain.GROCERIES, "Food & Pantry", "Groceries",
            Regex("""\b(grocery|groceries|oats|rice|atta|dal|flour|biscuits?|cookies?|chips|snacks?|chocolate|protein\s+bar|ice\s+cream|cooking\s+oil|coffee|tea|milk|noodles|pasta|spices?|masala|detergent)\b""", RegexOption.IGNORE_CASE),
            allowedByDefault = false
        )
    )

    fun detectGender(text: String): DealGender {
        val hasMen = MENS_SIGNAL.containsMatchIn(text)
        val hasWomen = WOMENS_SIGNAL.containsMatchIn(text)
        val hasKids = KIDS_SIGNAL.containsMatchIn(text)

        return when {
            hasMen && hasWomen -> DealGender.UNISEX
            WOMENS_ONLY_BRANDS.containsMatchIn(text) || BEAUTY_BRANDS.containsMatchIn(text) -> DealGender.WOMEN
            hasKids && !hasMen -> DealGender.KIDS
            hasWomen -> DealGender.WOMEN
            hasMen -> DealGender.MEN
            else -> DealGender.UNKNOWN
        }
    }

    /**
     * Classifies [text] into the most specific [TaxonomyNode] in Scout's hierarchy.
     */
    fun classify(text: String): TaxonomyNode {
        val gender = detectGender(text)

        // Known women's-only or beauty brands override generic clothing nouns like "T-shirt".
        if (BEAUTY_BRANDS.containsMatchIn(text)) {
            return TaxonomyNode(ProductDomain.BEAUTY, "Makeup", "Cosmetics", DealGender.WOMEN, false)
        }
        if (WOMENS_ONLY_BRANDS.containsMatchIn(text)) {
            return TaxonomyNode(ProductDomain.FASHION, "Women's Fashion", "Clothing", DealGender.WOMEN, false)
        }

        val rule = RULES.firstOrNull { it.keywords.containsMatchIn(text) }
        if (rule == null) {
            // Check known dermatology / grooming brands when no explicit product noun appeared.
            if (DERM_GROOMING_BRANDS.containsMatchIn(text)) {
                return TaxonomyNode(
                    domain = ProductDomain.PERSONAL_CARE,
                    group = "Skincare & Grooming",
                    subcategory = "Care",
                    genderHint = if (gender == DealGender.UNKNOWN) DealGender.UNISEX else gender,
                    isAllowedByDefault = gender != DealGender.WOMEN && gender != DealGender.KIDS
                )
            }
            return TaxonomyNode(
                domain = ProductDomain.UNKNOWN,
                group = "",
                subcategory = "",
                genderHint = gender,
                isAllowedByDefault = false
            )
        }

        val resolvedGender = when {
            rule.forcedGender != DealGender.UNKNOWN -> rule.forcedGender
            gender != DealGender.UNKNOWN -> gender
            else -> DealGender.UNKNOWN
        }

        val resolvedGroup = when {
            rule.domain == ProductDomain.FASHION && rule.forcedGender == DealGender.UNKNOWN -> {
                when (resolvedGender) {
                    DealGender.WOMEN -> "Women's Fashion"
                    DealGender.KIDS -> "Kids' Fashion"
                    DealGender.MEN, DealGender.UNISEX -> "Men's Fashion"
                    DealGender.UNKNOWN -> rule.group
                }
            }
            else -> rule.group
        }

        val isAllowed = rule.allowedByDefault &&
            resolvedGender != DealGender.WOMEN &&
            resolvedGender != DealGender.KIDS

        return TaxonomyNode(
            domain = rule.domain,
            group = resolvedGroup,
            subcategory = rule.subcategory,
            genderHint = resolvedGender,
            isAllowedByDefault = isAllowed
        )
    }

    /**
     * Maps a [TaxonomyNode] to Scout's concise UI category name used by thumbnails and cards.
     */
    fun shortCategoryLabel(node: TaxonomyNode): String? = when (node.domain) {
        ProductDomain.PERSONAL_CARE -> "Grooming"
        ProductDomain.FASHION -> when {
            node.subcategory in setOf("T-Shirts", "Shirts") -> "Topwear"
            node.subcategory in setOf("Sweatpants & Joggers", "Jeans & Denim", "Trousers & Shorts") -> "Bottomwear"
            node.subcategory == "Outerwear" -> "Outerwear"
            node.group == "Footwear" || node.subcategory == "Footwear" || node.subcategory == "Shoes & Sneakers" -> "Footwear"
            node.group == "Accessories" || node.subcategory == "Accessories" || node.subcategory == "Watches & Carry" -> "Accessories"
            else -> "Apparel"
        }
        else -> null
    }

    private val DERM_GROOMING_BRANDS = Regex(
        """\b(cerave|cetaphil|minimalist|derma\s*co|neutrogena|la\s*roche[- ]?posay|bioderma|re'?equil|beardo|ustraa|bombay\s*shaving|gillette)\b""",
        RegexOption.IGNORE_CASE
    )
}
