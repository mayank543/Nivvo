package com.example.scout.domain.extraction

import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.taxonomy.DealGender
import com.example.scout.domain.taxonomy.ProductDomain
import com.example.scout.domain.taxonomy.ProductTaxonomy
import com.example.scout.domain.taxonomy.TaxonomyNode

/**
 * Structured entities extracted deterministically (rule-based NER / information extraction)
 * from a deal notification or enriched product listing.
 *
 * Includes brand normalization (entity resolution), hierarchical taxonomy classification,
 * gender detection, materials, attributes, retailer, and sale type.
 */
data class DealEntities(
    val brand: String? = null,
    val taxonomy: TaxonomyNode,
    val gender: DealGender,
    val materials: List<String> = emptyList(),
    val attributes: List<String> = emptyList(),
    val retailer: String? = null,
    val saleType: String? = null,
    val sellingPriceInr: Double? = null,
    val mrpInr: Double? = null,
    val discountPercent: Int? = null
) {
    val hasDisplayableMeta: Boolean
        get() = taxonomy.domain != ProductDomain.UNKNOWN ||
            gender != DealGender.UNKNOWN ||
            materials.isNotEmpty() ||
            attributes.isNotEmpty() ||
            saleType != null
}

object DealEntityExtractor {

    /**
     * Brand normalization / entity resolution table: maps common aliases and spellings
     * to a single canonical brand name.
     */
    private val BRAND_ALIASES: List<Pair<Regex, String>> = listOf(
        brandPattern("""u\.?\s*s\.?\s*polo(?:\s+assn\.?)?|uspa""") to "U.S. Polo Assn.",
        brandPattern("""under\s+armour""") to "Under Armour",
        brandPattern("""new\s+balance""") to "New Balance",
        brandPattern("""allen\s+solly""") to "Allen Solly",
        brandPattern("""peter\s+england""") to "Peter England",
        brandPattern("""tommy\s+hilfiger""") to "Tommy Hilfiger",
        brandPattern("""louis\s+philippe""") to "Louis Philippe",
        brandPattern("""van\s+heusen""") to "Van Heusen",
        brandPattern("""marks\s*(?:&|and)\s*spencer|m\s*&\s*s""") to "Marks & Spencer",
        brandPattern("""jack\s*(?:&|and)\s*jones""") to "Jack & Jones",
        brandPattern("""rare\s+rabbit""") to "Rare Rabbit",
        brandPattern("""the\s+bear\s+house""") to "The Bear House",
        brandPattern("""the\s+souled\s+store""") to "The Souled Store",
        brandPattern("""mast\s*(?:&|and)\s*harbour""") to "Mast & Harbour",
        brandPattern("""flying\s+machine""") to "Flying Machine",
        brandPattern("""pepe\s+jeans""") to "Pepe Jeans",
        brandPattern("""red\s+tape""") to "Red Tape",
        brandPattern("""levi'?s""") to "Levi's",
        brandPattern("""h\s*(?:&|and)\s*m""") to "H&M",
        brandPattern("""adidas(?:\s+originals)?""") to "Adidas",
        brandPattern("""nike""") to "Nike",
        brandPattern("""puma""") to "Puma",
        brandPattern("""reebok""") to "Reebok",
        brandPattern("""decathlon""") to "Decathlon",
        brandPattern("""kalenji""") to "Kalenji",
        brandPattern("""quechua""") to "Quechua",
        brandPattern("""domyos""") to "Domyos",
        brandPattern("""asics""") to "Asics",
        brandPattern("""skechers""") to "Skechers",
        brandPattern("""hrx(?:\s+by\s+hrithik\s+roshan)?""") to "HRX",
        brandPattern("""roadster""") to "Roadster",
        brandPattern("""wrogn""") to "Wrogn",
        brandPattern("""beyoung""") to "Beyoung",
        brandPattern("""snitch""") to "Snitch",
        brandPattern("""zara""") to "Zara",
        brandPattern("""uniqlo""") to "Uniqlo",
        brandPattern("""arrow""") to "Arrow",
        brandPattern("""mufti""") to "Mufti",
        brandPattern("""raymond""") to "Raymond",
        brandPattern("""woodland""") to "Woodland",
        brandPattern("""clarks""") to "Clarks",
        brandPattern("""birkenstock""") to "Birkenstock",
        brandPattern("""crocs""") to "Crocs",
        brandPattern("""campus""") to "Campus",
        brandPattern("""clovia""") to "Clovia",
        brandPattern("""zivame""") to "Zivame",
        brandPattern("""biba""") to "Biba",
        brandPattern("""libas""") to "Libas",
        brandPattern("""cerave|cera\s+ve""") to "CeraVe",
        brandPattern("""cetaphil""") to "Cetaphil",
        brandPattern("""minimalist""") to "Minimalist",
        brandPattern("""(?:the\s+)?derma\s*co""") to "The Derma Co",
        brandPattern("""neutrogena""") to "Neutrogena",
        brandPattern("""la\s*roche[- ]?posay""") to "La Roche-Posay",
        brandPattern("""bioderma""") to "Bioderma",
        brandPattern("""re'?equil""") to "Re'equil",
        brandPattern("""dot\s*(?:&|and)\s*key""") to "Dot & Key",
        brandPattern("""plum""") to "Plum",
        brandPattern("""garnier""") to "Garnier",
        brandPattern("""nivea""") to "Nivea",
        brandPattern("""pond'?s""") to "Pond's",
        brandPattern("""vaseline""") to "Vaseline",
        brandPattern("""himalaya""") to "Himalaya",
        brandPattern("""mamaearth""") to "Mamaearth",
        brandPattern("""beardo""") to "Beardo",
        brandPattern("""ustraa""") to "Ustraa",
        brandPattern("""bombay\s+shaving(?:\s+company)?|\bbsc\b""") to "Bombay Shaving Company",
        brandPattern("""gillette""") to "Gillette",
        brandPattern("""philips""") to "Philips",
        brandPattern("""braun""") to "Braun",
        brandPattern("""milton""") to "Milton",
        brandPattern("""cello""") to "Cello",
        brandPattern("""borosil""") to "Borosil",
        brandPattern("""samsung""") to "Samsung",
        brandPattern("""apple""") to "Apple",
        brandPattern("""oneplus""") to "OnePlus",
        brandPattern("""sony""") to "Sony",
        brandPattern("""jbl""") to "JBL",
        brandPattern("""boat""") to "boAt",
        brandPattern("""noise""") to "Noise"
    )

    private val MATERIAL_PATTERNS: List<Pair<Regex, String>> = listOf(
        brandPattern("""cotton\s+blend""") to "Cotton blend",
        brandPattern("""cotton""") to "Cotton",
        brandPattern("""polyester""") to "Polyester",
        brandPattern("""dri[- ]?fit""") to "Dri-FIT",
        brandPattern("""linen""") to "Linen",
        brandPattern("""denim""") to "Denim",
        brandPattern("""fleece""") to "Fleece",
        brandPattern("""wool(?:len)?""") to "Wool",
        brandPattern("""nylon""") to "Nylon",
        brandPattern("""leather""") to "Leather",
        brandPattern("""suede""") to "Suede",
        brandPattern("""mesh""") to "Mesh",
        brandPattern("""lycra|spandex|elastane""") to "Stretch blend",
        brandPattern("""stainless\s+steel""") to "Stainless steel"
    )

    private val ATTRIBUTE_PATTERNS: List<Pair<Regex, String>> = listOf(
        brandPattern("""slim\s+fit""") to "Slim fit",
        brandPattern("""regular\s+fit""") to "Regular fit",
        brandPattern("""relaxed\s+fit""") to "Relaxed fit",
        brandPattern("""oversized""") to "Oversized",
        brandPattern("""waterproof""") to "Waterproof",
        brandPattern("""breathable""") to "Breathable",
        brandPattern("""lightweight""") to "Lightweight",
        brandPattern("""quick[- ]?dry""") to "Quick dry",
        brandPattern("""zip(?:per)?\s+pockets?""") to "Zipper pocket",
        brandPattern("""full\s+sleeve""") to "Full sleeve",
        brandPattern("""half\s+sleeve""") to "Half sleeve",
        brandPattern("""sleeveless""") to "Sleeveless",
        brandPattern("""hooded""") to "Hooded",
        brandPattern("""solid""") to "Solid",
        brandPattern("""striped""") to "Striped",
        brandPattern("""checked|checkered""") to "Checked",
        brandPattern("""spf\s*\d{2}\+?""") to "SPF",
        brandPattern("""salicylic\s+acid""") to "Salicylic Acid",
        brandPattern("""niacinamide""") to "Niacinamide",
        brandPattern("""retinol""") to "Retinol",
        brandPattern("""hyaluronic(?:\s+acid)?""") to "Hyaluronic Acid"
    )

    private val SALE_TYPE_PATTERNS: List<Pair<Regex, String>> = listOf(
        brandPattern("""flash\s+sale""") to "Flash sale",
        brandPattern("""clearance""") to "Clearance",
        brandPattern("""mega\s+loot|loot""") to "Loot deal",
        brandPattern("""price\s+drop""") to "Price drop",
        brandPattern("""steal\s+deal""") to "Steal deal",
        brandPattern("""bank\s+offer""") to "Bank offer",
        brandPattern("""coupon""") to "Coupon offer",
        brandPattern("""flat\s+\d{1,2}\s*%""") to "Flat discount",
        brandPattern("""end\s+of\s+reason|eors""") to "EORS",
        brandPattern("""big\s+billion""") to "Big Billion",
        brandPattern("""great\s+indian""") to "Great Indian Festival"
    )

    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    fun extractBrand(text: String): String? =
        BRAND_ALIASES.firstOrNull { (regex, _) -> regex.containsMatchIn(text) }?.second

    fun extract(deal: RawDealInput, enrichment: ExtractedProduct?): DealEntities {
        val rawTitle = deal.rawTitle?.takeUnless {
            deal.source == DealSource.NOTIFICATION && DealTextParser.isGenericOrChannelTitle(it)
        }
        val combined = listOfNotNull(
            enrichment?.title,
            enrichment?.brand,
            enrichment?.category,
            enrichment?.description,
            rawTitle,
            deal.rawText
        ).joinToString(" ").replace(URL_REGEX, " ")

        val normalizedBrand = enrichment?.brand?.let { extractBrand(it) ?: it }
            ?: extractBrand(combined)
        val taxonomy = ProductTaxonomy.classify(combined)
        val materials = MATERIAL_PATTERNS
            .filter { (regex, _) -> regex.containsMatchIn(combined) }
            .map { it.second }
            .distinct()
            .take(3)
        val attributes = ATTRIBUTE_PATTERNS
            .mapNotNull { (regex, label) ->
                val match = regex.find(combined) ?: return@mapNotNull null
                if (label == "SPF") match.value.uppercase().replace(Regex("""\s+"""), " ")
                else label
            }
            .distinct()
            .take(4)
        val saleType = SALE_TYPE_PATTERNS.firstOrNull { (regex, _) ->
            regex.containsMatchIn(combined)
        }?.second
        val retailer = enrichment?.retailer
            ?: RetailerCatalog.knownRetailerForUrl(deal.normalizedUrl ?: deal.extractedUrl)
            ?: RetailerCatalog.retailerFromText(combined)

        return DealEntities(
            brand = normalizedBrand,
            taxonomy = taxonomy,
            gender = taxonomy.genderHint,
            materials = materials,
            attributes = attributes,
            retailer = retailer,
            saleType = saleType,
            sellingPriceInr = enrichment?.sellingPriceInr,
            mrpInr = enrichment?.mrpInr,
            discountPercent = enrichment?.advertisedDiscountPercent
        )
    }

    private fun brandPattern(expr: String): Regex =
        Regex("""(?<![\p{L}\p{N}])(?:$expr)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
}
