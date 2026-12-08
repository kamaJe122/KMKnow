package com.kamaje122.kmknow.engine

data class GlossaryHit(
    val canonicalTitle: String,
    val categoryBadge: String,
    val oneLineExplanation: String,
    val detailNote: String = ""
)

/**
 * 高頻現代流行語、網路新詞、心理社會概念、AI／科技縮寫與財經術語速查表：
 * 補足傳統百科與教育部國語辭典較難精準命中的現代日常選字情境。
 */
object ModernTermsGlossary {

    private val entries: List<Pair<Set<String>, GlossaryHit>> = listOf(
        setOf("情緒價值", "情绪价值", "emotionalvalue") to GlossaryHit(
            canonicalTitle = "情緒價值",
            categoryBadge = "💬 心理／現代流行語",
            oneLineExplanation = "指在人際互動中，能帶給他人「被理解、安心、快樂、支持與放鬆」等正向情緒感受的能力與心理價值。",
            detailNote = "最早源於行銷學（顧客感受到的正向情緒收益與負向情緒成本之差），現廣泛用於形容伴侶、朋友或內容創作者提供心靈慰藉與共鳴的能力。"
        ),
        setOf("破防") to GlossaryHit(
            canonicalTitle = "破防",
            categoryBadge = "💬 網路流行語",
            oneLineExplanation = "原為遊戲術語「攻破對手防禦」，現指內心被某句話或某件事深深觸動、戳中痛點，導致心理防線失守（感動、心酸或生氣）。"
        ),
        setOf("內卷", "内卷", "內捲", "involution") to GlossaryHit(
            canonicalTitle = "內卷（內捲）",
            categoryBadge = "💬 社會流行語",
            oneLineExplanation = "指群體內部為了爭奪有限資源而陷入「過度且非理性的惡性競爭」，人人付出更多努力卻沒有換來整體實質成長（白忙一場）。"
        ),
        setOf("躺平") to GlossaryHit(
            canonicalTitle = "躺平",
            categoryBadge = "💬 社會流行語",
            oneLineExplanation = "指面對高壓競爭與內卷環境時，選擇降低物慾、不盲目加班買房、維持最低生活需求以求心靈平靜的生活態度。"
        ),
        setOf("割韭菜", "韭菜") to GlossaryHit(
            canonicalTitle = "割韭菜",
            categoryBadge = "💰 財經／網路用語",
            oneLineExplanation = "比喻市場主力、大戶或商家利用資訊不對稱，反覆收割一般散戶或消費者金錢利益（散戶虧損退場後又有新散戶像韭菜般長出來）。"
        ),
        setOf("煤氣燈效應", "煤氣燈操縱", "gaslighting", "gaslight") to GlossaryHit(
            canonicalTitle = "煤氣燈效應 (Gaslighting)",
            categoryBadge = "🧠 心理學概念",
            oneLineExplanation = "一種心理操縱手段，操控者透過否定、扭曲事實或質疑對方記憶，讓受害者逐漸懷疑自己的認知與理智、進而依附操控者。"
        ),
        setOf("pua") to GlossaryHit(
            canonicalTitle = "PUA（精神控制／打壓操縱）",
            categoryBadge = "💬 心理／網路用語",
            oneLineExplanation = "原為搭訕藝術家（Pick-up Artist）縮寫，現泛指在感情、職場或家庭中透過持續否定、貶低與忽冷忽熱來摧毀對方自信並加以控制的行為。"
        ),
        setOf("fomo") to GlossaryHit(
            canonicalTitle = "FOMO（錯失恐懼症）",
            categoryBadge = "🧠 心理／投資用語",
            oneLineExplanation = "Fear Of Missing Out 的縮寫，指「害怕自己錯過熱門話題、社交活動或投資暴漲機會」而產生焦慮、急著跟風的心理狀態。"
        ),
        setOf("jomo") to GlossaryHit(
            canonicalTitle = "JOMO（錯失的快樂）",
            categoryBadge = "🧠 生活心理",
            oneLineExplanation = "Joy Of Missing Out 的縮寫，與 FOMO 相反，指放下社群比較與跟風焦慮，享受獨處與當下節奏的自在感。"
        ),
        setOf("暈船", "晕船") to GlossaryHit(
            canonicalTitle = "暈船",
            categoryBadge = "💬 感情流行語",
            oneLineExplanation = "除指搭船頭暈外，在現代感情用語中指在曖昧或未確立關係時「不小心動了真感情、深陷其中無法自拔」。"
        ),
        setOf("海王", "海后") to GlossaryHit(
            canonicalTitle = "海王",
            categoryBadge = "💬 感情流行語",
            oneLineExplanation = "比喻在感情中同時與許多對象曖昧撒網、把備胎當成池塘裡的魚一樣養著的高段位花心人士。"
        ),
        setOf("炎上") to GlossaryHit(
            canonicalTitle = "炎上",
            categoryBadge = "💬 社群流行語",
            oneLineExplanation = "源自日文網路用語，指公眾人物、品牌或貼文因爭議言行在網路上引發大規模批評與砲轟，有如烈火延燒。"
        ),
        setOf("課金", "氪金") to GlossaryHit(
            canonicalTitle = "課金",
            categoryBadge = "🎮 遊戲／數位消費",
            oneLineExplanation = "源自日文「收費（課金）」，指在免費手機遊戲或網路服務中花真錢購買虛擬寶物、抽卡或加值功能。"
        ),
        setOf("i人") to GlossaryHit(
            canonicalTitle = "i 人（MBTI 內向型）",
            categoryBadge = "💬 人格／流行語",
            oneLineExplanation = "源自 MBTI 性格測驗中的 Introvert（內向型），指主要透過「獨處」來恢復能量、在過多社交場合容易耗電的人。"
        ),
        setOf("e人") to GlossaryHit(
            canonicalTitle = "e 人（MBTI 外向型）",
            categoryBadge = "💬 人格／流行語",
            oneLineExplanation = "源自 MBTI 性格測驗中的 Extravert（外向型），指透過「與人互動、社交聚會」來獲取能量、樂於向外表達的人。"
        ),
        setOf("社恐") to GlossaryHit(
            canonicalTitle = "社恐（社交恐懼）",
            categoryBadge = "💬 日常流行語",
            oneLineExplanation = "「社交恐懼」的簡稱，日常口語常用來形容害怕與陌生人寒暄、在人群中容易緊張尷尬而想逃避社交的狀態。"
        ),
        setOf("社牛") to GlossaryHit(
            canonicalTitle = "社牛（社交牛逼症）",
            categoryBadge = "💬 日常流行語",
            oneLineExplanation = "與「社恐」相反，形容人在任何場合面對陌生人都能毫不怯場、極度自來熟且放得開的超強社交能力。"
        ),
        setOf("etf") to GlossaryHit(
            canonicalTitle = "ETF（指數股票型基金）",
            categoryBadge = "💰 財經投資術語",
            oneLineExplanation = "一種把「一籃子股票或債券」打包起來、能像一般股票一樣在證券市場隨時買賣的基金，常用來分散風險並追蹤大盤指數。"
        ),
        setOf("本益比", "peratio", "p/e", "pe值") to GlossaryHit(
            canonicalTitle = "本益比 (P/E Ratio)",
            categoryBadge = "💰 財經投資術語",
            oneLineExplanation = "「股價 ÷ 每股盈餘 (EPS)」，代表以目前獲利速度需要幾年才能回本，常用來衡量一檔股票目前股價偏貴或偏便宜。"
        ),
        setOf("殖利率", "股息殖利率") to GlossaryHit(
            canonicalTitle = "現金殖利率",
            categoryBadge = "💰 財經投資術語",
            oneLineExplanation = "「每年配發的現金股利 ÷ 買進股價」，用來衡量買股票領股息相當於多少百分比的年化現金回報率。"
        ),
        setOf("llm", "大型語言模型", "大語言模型") to GlossaryHit(
            canonicalTitle = "LLM（大型語言模型）",
            categoryBadge = "💻 AI 科技術語",
            oneLineExplanation = "Large Language Model 的縮寫，指透過海量文本訓練、能理解並生成人類語言、寫程式與推理的 AI 模型（如 Gemini、GPT、Claude）。"
        ),
        setOf("agi", "通用人工智慧") to GlossaryHit(
            canonicalTitle = "AGI（通用人工智慧）",
            categoryBadge = "💻 AI 科技術語",
            oneLineExplanation = "Artificial General Intelligence 的縮寫，指具備與人類同等甚至超越人類、能跨領域自主學習並解決各種未知問題的強人工智慧。"
        ),
        setOf("rag", "檢索增強生成") to GlossaryHit(
            canonicalTitle = "RAG（檢索增強生成）",
            categoryBadge = "💻 AI 科技術語",
            oneLineExplanation = "讓 AI 在回答問題前「先去外部資料庫或文件搜尋最新事實」，再結合搜尋結果生成答案的技術，能大幅減少 AI 瞎編（幻覺）。"
        ),
        setOf("mcp") to GlossaryHit(
            canonicalTitle = "MCP（模型上下文協定）",
            categoryBadge = "💻 AI 科技術語",
            oneLineExplanation = "Model Context Protocol 的縮寫，一套讓 AI 助理能用統一標準安全連接各種外部工具、資料庫與應用程式的開放協定。"
        ),
        setOf("ota") to GlossaryHit(
            canonicalTitle = "OTA（空中下載更新）",
            categoryBadge = "💻 科技術語",
            oneLineExplanation = "Over-The-Air 的縮寫，指手機、App 或電動車直接透過無線網路在線上接收並安裝新版軟體更新，不需接電腦傳輸線。"
        ),
        setOf("oled") to GlossaryHit(
            canonicalTitle = "OLED（有機發光二極體）",
            categoryBadge = "💻 顯示科技術語",
            oneLineExplanation = "每個像素都能獨立自發光的螢幕面板技術，顯示黑色時像素直接關閉，因此擁有極致純黑、超高對比度、省電與輕薄可彎曲特性。"
        )
    )

    fun find(query: String): GlossaryHit? {
        val key = QueryNormalizer.compactForCompare(query)
        if (key.isBlank()) return null
        return entries.firstOrNull { (keys, _) -> key in keys }?.second
    }
}
