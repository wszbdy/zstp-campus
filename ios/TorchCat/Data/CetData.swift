import Foundation

struct ParsedCet: Equatable {
    let totalScore: Int?
    let oralGrade: String?
}

struct CetResult: Equatable {
    let totalScore: Int?
    let oralGrade: String?
    let updatedAt: Double
}

/// Parses the official CET result text ("笔试总分：425", "口试等级：A").
func parseCetResultText(_ text: String) -> ParsedCet? {
    if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return nil }
    let hasMarker = text.contains("笔试总分") || text.contains("口试等级")
    if !hasMarker { return nil }
    var total: Int? = nil
    if let groups = regexGroups("笔试总分\\s*[：:]?\\s*(\\d{2,3})", text) {
        total = Int(groups[1])
    }
    var oral: String? = nil
    if let groups = regexGroups("口试等级\\s*[：:]?\\s*([^\\s，,；;]{1,4})", text) {
        let value = groups[1].trimmingCharacters(in: .whitespaces)
        if !value.isEmpty { oral = value }
    }
    if total == nil && oral == nil { return nil }
    return ParsedCet(totalScore: total, oralGrade: oral)
}

final class CetStore {
    private let defaults = UserDefaults.standard

    func load() -> CetResult? {
        guard defaults.object(forKey: "cet.updated_at") != nil else { return nil }
        let storedTotal = defaults.integer(forKey: "cet.total")
        let total = storedTotal >= 0 ? storedTotal : nil
        let oralText = defaults.string(forKey: "cet.oral")?.trimmingCharacters(in: .whitespacesAndNewlines)
        let oral = (oralText?.isEmpty ?? true) ? nil : oralText
        return CetResult(totalScore: total, oralGrade: oral, updatedAt: defaults.double(forKey: "cet.updated_at"))
    }

    func save(_ result: CetResult) {
        defaults.set(result.totalScore ?? -1, forKey: "cet.total")
        defaults.set(result.oralGrade, forKey: "cet.oral")
        defaults.set(result.updatedAt, forKey: "cet.updated_at")
    }
}
