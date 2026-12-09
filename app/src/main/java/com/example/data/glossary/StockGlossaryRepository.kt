package com.example.data.glossary

enum class GlossaryCategory(val label: String) {
    ALL("All"),
    VALUATION("Valuation"),
    PROFIT_GROWTH("Profit & Growth"),
    SAFETY_DEBT("Safety & Debt"),
    IPO_BASICS("IPO Basics")
}

data class StockGlossaryTerm(
    val id: String,
    val term: String,
    val shortAlias: String,
    val category: GlossaryCategory,
    val simpleMeaning: String,
    val everydayExample: String,
    val ruleOfThumb: String,
    val keywords: List<String> = emptyList()
)

object StockGlossaryRepository {

    val popularTermIds: List<String> = listOf(
        "pe_ratio",
        "ebitda",
        "market_cap",
        "roe",
        "gmp",
        "debt_to_equity"
    )

    val allTerms: List<StockGlossaryTerm> = listOf(
        StockGlossaryTerm(
            id = "pe_ratio",
            term = "P/E Ratio",
            shortAlias = "Price-to-Earnings",
            category = GlossaryCategory.VALUATION,
            simpleMeaning = "Shows how many rupees you are paying for every ₹1 of yearly profit the company makes.",
            everydayExample = "If a shop earns ₹1 lakh profit a year and sells for ₹15 lakh, its P/E is 15x. Paying ₹80 lakh (80x) means it is much pricier.",
            ruleOfThumb = "Compare a company's P/E with similar listed rivals. Lower or similar P/E usually means a fairer price.",
            keywords = listOf("pe", "p/e", "price to earnings", "valuation", "expensive", "cheap", "multiple")
        ),
        StockGlossaryTerm(
            id = "ebitda",
            term = "EBITDA",
            shortAlias = "Operating Cash Profit",
            category = GlossaryCategory.PROFIT_GROWTH,
            simpleMeaning = "Profit a company earns from its core day-to-day business before paying bank interest, taxes, and machinery wear-and-tear.",
            everydayExample = "Think of a restaurant's profit from selling food after paying staff and ingredients, before subtracting bank loan EMIs and income tax.",
            ruleOfThumb = "Steadily rising EBITDA and EBITDA margin (%) show the core business itself is healthy and scalable.",
            keywords = listOf("ebitda", "operating profit", "margin", "core profit", "cash flow")
        ),
        StockGlossaryTerm(
            id = "market_cap",
            term = "Market Cap",
            shortAlias = "Market Capitalization",
            category = GlossaryCategory.VALUATION,
            simpleMeaning = "The total price tag of the entire company on the stock market (Share Price × Total Shares).",
            everydayExample = "If a company has 1 crore shares priced at ₹200 each, its Market Cap is ₹200 Crore. A ₹50 share is NOT automatically 'cheaper' than a ₹2,000 share!",
            ruleOfThumb = "Large-cap companies are usually steadier; smaller-cap companies can grow faster but swing sharply up and down.",
            keywords = listOf("market cap", "mcap", "market capitalization", "company size", "large cap", "mid cap", "small cap")
        ),
        StockGlossaryTerm(
            id = "roe",
            term = "ROE",
            shortAlias = "Return on Equity",
            category = GlossaryCategory.PROFIT_GROWTH,
            simpleMeaning = "How many rupees of profit the company generates each year for every ₹100 of shareholders' own money.",
            everydayExample = "If owners put ₹100 into a business and it makes ₹18 net profit this year, its ROE is 18%.",
            ruleOfThumb = "Consistent ROE of 15% or higher over 3+ years usually signals a strong, well-managed business.",
            keywords = listOf("roe", "return on equity", "profit efficiency", "shareholder return")
        ),
        StockGlossaryTerm(
            id = "roce",
            term = "ROCE",
            shortAlias = "Return on Capital Employed",
            category = GlossaryCategory.PROFIT_GROWTH,
            simpleMeaning = "Like ROE, but measures profit generated from BOTH owners' money AND borrowed bank loans combined.",
            everydayExample = "If a factory uses ₹60 of its own cash plus ₹40 in loans (₹100 total) and earns ₹20 operating profit, its ROCE is 20%.",
            ruleOfThumb = "ROCE above 15%—and higher than the bank loan interest rate—shows borrowed money is being used productively.",
            keywords = listOf("roce", "return on capital", "capital efficiency")
        ),
        StockGlossaryTerm(
            id = "pat",
            term = "PAT (Net Profit)",
            shortAlias = "Profit After Tax",
            category = GlossaryCategory.PROFIT_GROWTH,
            simpleMeaning = "The final take-home profit left in the company's pocket after paying EVERY expense, interest bill, and government tax.",
            everydayExample = "Like your monthly salary left over after paying rent, groceries, EMIs, and income tax.",
            ruleOfThumb = "Look for steady, real PAT growth over 2–3+ years—not just a one-time jump right before the IPO.",
            keywords = listOf("pat", "net profit", "bottom line", "earnings", "net income")
        ),
        StockGlossaryTerm(
            id = "revenue",
            term = "Revenue (Top Line)",
            shortAlias = "Total Sales",
            category = GlossaryCategory.PROFIT_GROWTH,
            simpleMeaning = "The total money collected from selling products or services before subtracting any costs.",
            everydayExample = "If a bakery sells 1,000 cakes at ₹500 each, its revenue is ₹5,00,000—even before paying for flour, oven bills, or staff.",
            ruleOfThumb = "Healthy long-term stocks grow revenue consistently because customer demand for their product is expanding.",
            keywords = listOf("revenue", "sales", "top line", "turnover", "income")
        ),
        StockGlossaryTerm(
            id = "profit_margin",
            term = "Profit Margin (%)",
            shortAlias = "Net Margin",
            category = GlossaryCategory.PROFIT_GROWTH,
            simpleMeaning = "Out of every ₹100 in sales, how many rupees actually stay with the company as net profit.",
            everydayExample = "A 15% profit margin means for every ₹100 customers spend, the company keeps ₹15 as pure profit.",
            ruleOfThumb = "Steady or rising profit margins over multiple years mean the company has strong pricing power.",
            keywords = listOf("margin", "profit margin", "net margin", "pat margin", "profitability")
        ),
        StockGlossaryTerm(
            id = "debt_to_equity",
            term = "Debt-to-Equity",
            shortAlias = "Loan vs Own Money",
            category = GlossaryCategory.SAFETY_DEBT,
            simpleMeaning = "Compares how much money the company has borrowed from banks versus how much of its own money it has.",
            everydayExample = "A ratio of 0.3x means the company owes ₹30 in loans for every ₹100 of its own capital—very manageable.",
            ruleOfThumb = "Debt-free or below 0.5x is generally safer for beginners (note: banks and NBFCs naturally carry higher ratios).",
            keywords = listOf("debt", "debt to equity", "d/e", "loans", "borrowing", "leverage")
        ),
        StockGlossaryTerm(
            id = "eps",
            term = "EPS",
            shortAlias = "Earnings Per Share",
            category = GlossaryCategory.VALUATION,
            simpleMeaning = "How much yearly net profit belongs to each single share you buy (Total Net Profit ÷ Total Shares).",
            everydayExample = "If a company earns ₹100 Crore profit and has 5 Crore shares, its EPS is ₹20 per share.",
            ruleOfThumb = "Rising EPS year after year is one of the strongest long-term drivers of a stock's price.",
            keywords = listOf("eps", "earnings per share", "profit per share")
        ),
        StockGlossaryTerm(
            id = "pb_ratio",
            term = "P/B & Book Value",
            shortAlias = "Price-to-Book",
            category = GlossaryCategory.VALUATION,
            simpleMeaning = "Compares the share price to the net worth (assets minus loans) backing each share on paper.",
            everydayExample = "If a company's net assets equal ₹100 per share (Book Value) and the stock trades at ₹250, its P/B ratio is 2.5x.",
            ruleOfThumb = "Especially useful for judging banks, finance companies, and manufacturing businesses.",
            keywords = listOf("pb", "p/b", "book value", "price to book", "net worth", "nav")
        ),
        StockGlossaryTerm(
            id = "promoter_holding",
            term = "Promoter Holding",
            shortAlias = "Founders' Stake",
            category = GlossaryCategory.SAFETY_DEBT,
            simpleMeaning = "The percentage of the company still owned by its founders or controlling family after the IPO.",
            everydayExample = "If founders keep 65% of the shares after listing, their own wealth depends heavily on the company succeeding.",
            ruleOfThumb = "50%+ post-IPO promoter holding with zero pledged shares is generally a reassuring sign.",
            keywords = listOf("promoter", "founder", "stake", "holding", "ownership", "skin in the game")
        ),
        StockGlossaryTerm(
            id = "business_moat",
            term = "Business Moat",
            shortAlias = "Competitive Advantage",
            category = GlossaryCategory.SAFETY_DEBT,
            simpleMeaning = "The special strength that stops competitors from easily stealing a company's customers.",
            everydayExample = "Like a castle surrounded by a wide moat—a trusted household brand, patents, switching costs, or unbeatable distribution.",
            ruleOfThumb = "Companies with clear moats can protect their profits and grow steadily for 5–10+ years.",
            keywords = listOf("moat", "competitive advantage", "brand", "rivals", "competition")
        ),
        StockGlossaryTerm(
            id = "gmp",
            term = "GMP",
            shortAlias = "Grey Market Premium",
            category = GlossaryCategory.IPO_BASICS,
            simpleMeaning = "An unofficial, informal estimate of how much extra traders are willing to pay above the IPO price before listing day.",
            everydayExample = "If an IPO is priced at ₹100 and GMP is +₹25, informal buzz expects listing near ₹125 (+25%).",
            ruleOfThumb = "GMP is NOT official or guaranteed—never buy for 3–5+ years based only on GMP hype.",
            keywords = listOf("gmp", "grey market", "listing gain", "premium")
        ),
        StockGlossaryTerm(
            id = "fresh_vs_ofs",
            term = "Fresh Issue vs OFS",
            shortAlias = "Where IPO Money Goes",
            category = GlossaryCategory.IPO_BASICS,
            simpleMeaning = "Fresh Issue money goes into the company to build factories or pay off loans; OFS (Offer for Sale) money goes to existing owners selling their shares.",
            everydayExample = "If an IPO is 100% OFS, zero new cash enters the company's bank account—early investors are simply cashing out.",
            ruleOfThumb = "A healthy Fresh Issue portion used for business growth or debt reduction is usually more reassuring.",
            keywords = listOf("ofs", "fresh issue", "offer for sale", "ipo proceeds", "exit")
        ),
        StockGlossaryTerm(
            id = "drhp_rhp",
            term = "DRHP & RHP",
            shortAlias = "Official IPO Rulebook",
            category = GlossaryCategory.IPO_BASICS,
            simpleMeaning = "The official document filed with SEBI containing the company's audited finances, business plan, and risk factors.",
            everydayExample = "DRHP is the draft version filed early (without final dates/price); RHP is the final version released right before bidding opens.",
            ruleOfThumb = "Always verify audited numbers and risk factors from the final RHP rather than social media rumors.",
            keywords = listOf("drhp", "rhp", "prospectus", "sebi", "filing")
        ),
        StockGlossaryTerm(
            id = "qib_nii_retail",
            term = "QIB / NII / Retail Sub",
            shortAlias = "IPO Demand Multiples",
            category = GlossaryCategory.IPO_BASICS,
            simpleMeaning = "Shows how many times different investor groups applied for shares: QIB = big mutual funds/banks, NII = wealthy investors, Retail = everyday investors up to ₹2L.",
            everydayExample = "Retail 10x means 10 times more retail bids came in than shares available—meaning allotment is via lucky draw (~1 in 10 chance).",
            ruleOfThumb = "Strong Day-3 QIB subscription often signals that professional institutional analysts like the company's valuation.",
            keywords = listOf("qib", "nii", "hni", "retail", "subscription", "oversubscribed", "allotment")
        ),
        StockGlossaryTerm(
            id = "lot_size",
            term = "Lot Size",
            shortAlias = "Minimum IPO Bundle",
            category = GlossaryCategory.IPO_BASICS,
            simpleMeaning = "In an IPO, you cannot buy just 1 share—you must apply in fixed bundles called 'lots' (usually ~₹14,000–₹15,000 per retail lot on Mainboard).",
            everydayExample = "If an IPO share is ₹500 and lot size is 30 shares, 1 lot costs ₹15,000, 2 lots cost ₹30,000, and so on.",
            ruleOfThumb = "For oversubscribed Mainboard IPOs, applying for 1 lot per family PAN gives better retail allotment odds than multiple lots on one PAN.",
            keywords = listOf("lot", "lot size", "minimum investment", "shares", "retail limit")
        )
    )

    fun search(query: String, category: GlossaryCategory = GlossaryCategory.ALL): List<StockGlossaryTerm> {
        val cleaned = query.trim().lowercase()
        val categoryFiltered = if (category == GlossaryCategory.ALL) {
            allTerms
        } else {
            allTerms.filter { it.category == category }
        }
        if (cleaned.isEmpty()) return categoryFiltered

        val normalizedQuery = cleaned.replace("/", "").replace("-", " ").replace(".", "")
        return categoryFiltered.filter { item ->
            val searchable = buildString {
                append(item.term).append(' ')
                append(item.shortAlias).append(' ')
                append(item.simpleMeaning).append(' ')
                append(item.keywords.joinToString(" "))
            }.lowercase()
            val normalizedSearchable = searchable.replace("/", "").replace("-", " ").replace(".", "")
            searchable.contains(cleaned) || normalizedSearchable.contains(normalizedQuery)
        }.sortedByDescending { item ->
            // Prioritize exact/prefix matches on term name or alias
            val termLower = item.term.lowercase()
            val aliasLower = item.shortAlias.lowercase()
            when {
                termLower == cleaned || termLower.replace("/", "") == normalizedQuery -> 3
                termLower.startsWith(cleaned) || aliasLower.startsWith(cleaned) -> 2
                termLower.contains(cleaned) || item.keywords.any { it.startsWith(cleaned) } -> 1
                else -> 0
            }
        }
    }
}
