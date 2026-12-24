import Foundation

func weekdayZh(_ date: Date) -> String {
    let labels = ["周一", "周二", "周三", "周四", "周五", "周六", "周日"]
    let index = DateUtil.weekdayMondayFirst(date) - 1
    return labels[min(max(index, 0), 6)]
}

func dateTitle(_ date: Date) -> String {
    "\(DateUtil.month(date))月\(DateUtil.day(date))日 · \(weekdayZh(date))"
}

func formatShortTime(_ unixSeconds: Double) -> String {
    let formatter = DateFormatter()
    formatter.locale = Locale(identifier: "en_US_POSIX")
    formatter.dateFormat = "MM-dd HH:mm"
    return formatter.string(from: Date(timeIntervalSince1970: unixSeconds))
}

func formatFixed(_ value: Double, digits: Int) -> String {
    String(format: "%.\(digits)f", value)
}

let monthAbbreviations = [
    "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
    "JUL", "AUG", "SEP", "OCT", "NOV", "DEC",
]

func monthAbbreviation(_ month: Int) -> String {
    monthAbbreviations[min(max(month - 1, 0), 11)]
}

/// Identifies a calendar month (year * 12 + month) for paging.
struct MonthKey: Hashable {
    let year: Int
    let month: Int

    init(year: Int, month: Int) {
        self.year = year
        self.month = month
    }

    init(date: Date) {
        self.year = DateUtil.year(date)
        self.month = DateUtil.month(date)
    }

    func advanced(by months: Int) -> MonthKey {
        let total = year * 12 + (month - 1) + months
        return MonthKey(year: total / 12, month: total % 12 + 1)
    }

    func monthIndex(from other: MonthKey) -> Int {
        (year - other.year) * 12 + (month - other.month)
    }
}
