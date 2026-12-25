import XCTest
@testable import TorchCat

final class PowerWebJsTests: XCTestCase {
    func testAllowsOnlyHttpsSchoolDomains() {
        XCTAssertTrue(PowerWebJs.isAllowedSchoolHost("https://ecardhall.zstp.edu.cn/"))
        XCTAssertTrue(PowerWebJs.isAllowedSchoolHost("https://sso.zstp.edu.cn/login?next=1"))
        XCTAssertTrue(PowerWebJs.isAllowedSchoolHost("https://zstp.edu.cn"))
        XCTAssertTrue(PowerWebJs.isAllowedSchoolHost("HTTPS://EcardUser.ZSTP.EDU.CN/powerfee/index"))

        XCTAssertFalse(PowerWebJs.isAllowedSchoolHost("http://ecardhall.zstp.edu.cn/"))
        XCTAssertFalse(PowerWebJs.isAllowedSchoolHost("https://evil.com/?next=zstp.edu.cn"))
        XCTAssertFalse(PowerWebJs.isAllowedSchoolHost("https://zstp.edu.cn.evil.com/"))
        XCTAssertFalse(PowerWebJs.isAllowedSchoolHost("https://evilzstp.edu.cn/"))
        XCTAssertFalse(PowerWebJs.isAllowedSchoolHost("https://zstp.edu.cn@evil.com/"))
        XCTAssertFalse(PowerWebJs.isAllowedSchoolHost("javascript:alert(1)//zstp.edu.cn"))
        XCTAssertFalse(PowerWebJs.isAllowedSchoolHost(""))
        XCTAssertFalse(PowerWebJs.isAllowedSchoolHost(nil))
        XCTAssertFalse(PowerWebJs.isAllowedSchoolHost("not a url"))
    }

    func testSchoolCookieDomains() {
        XCTAssertTrue(PowerWebJs.isSchoolCookieDomain(".zstp.edu.cn"))
        XCTAssertTrue(PowerWebJs.isSchoolCookieDomain("ecardhall.zstp.edu.cn"))
        XCTAssertTrue(PowerWebJs.isSchoolCookieDomain("zstp.edu.cn"))
        XCTAssertFalse(PowerWebJs.isSchoolCookieDomain("evilzstp.edu.cn"))
        XCTAssertFalse(PowerWebJs.isSchoolCookieDomain("zstp.edu.cn.evil.com"))
        XCTAssertFalse(PowerWebJs.isSchoolCookieDomain("example.com"))
    }

    func testFillJsQuotesValuesInSinglePass() {
        let js = PowerWebJs.fillJs(username: "u__PASSWORD__", password: "p\"a\\s__USERNAME__")
        XCTAssertTrue(js.contains("\"u__PASSWORD__\""))
        XCTAssertTrue(js.contains("\"p\\\"a\\\\s__USERNAME__\""))
        XCTAssertEqual(js.components(separatedBy: "__USERNAME__").count - 1, 1)
        XCTAssertEqual(js.components(separatedBy: "__PASSWORD__").count - 1, 1)
    }

    func testParsesPollPayloadFromWebView() {
        let payload = "{\"href\":\"https://ecardhall.zstp.edu.cn/\",\"text\":\"电费充值\",\"hasUser\":false,\"hasPass\":false,\"verify\":false}"
        let parsed = PowerWebJs.parsePollPayload(payload)
        XCTAssertEqual(parsed?["href"] as? String, "https://ecardhall.zstp.edu.cn/")
        XCTAssertEqual(parsed?["text"] as? String, "电费充值")
        XCTAssertEqual(parsed?["verify"] as? Bool, false)
        XCTAssertNil(PowerWebJs.parsePollPayload("not-json"))
        XCTAssertNil(PowerWebJs.parsePollPayload(nil))
    }
}

final class SessionCheckGateTests: XCTestCase {
    func testJwSixtySecondGate() {
        let gate = SessionCheckGate(intervalMs: 60_000)
        XCTAssertTrue(gate.shouldCheck(nowMs: 100_000, lastCompletedAt: 0, inProgress: false))
        XCTAssertFalse(gate.shouldCheck(nowMs: 100_000, lastCompletedAt: 50_000, inProgress: false))
        XCTAssertFalse(gate.shouldCheck(nowMs: 120_000, lastCompletedAt: 50_000, inProgress: true))
        XCTAssertTrue(gate.shouldCheck(nowMs: 110_000, lastCompletedAt: 50_000, inProgress: false))
    }

    func testPowerFiveMinuteGate() {
        let gate = SessionCheckGate(intervalMs: 300_000)
        XCTAssertFalse(gate.shouldCheck(nowMs: 349_999, lastCompletedAt: 50_000, inProgress: false))
        XCTAssertTrue(gate.shouldCheck(nowMs: 350_000, lastCompletedAt: 50_000, inProgress: false))
        XCTAssertFalse(gate.shouldCheck(nowMs: 400_000, lastCompletedAt: 50_000, inProgress: true))
    }
}

final class PowerCredentialPolicyTests: XCTestCase {
    func testReuseJwBadCredentialInvalidatesJwAndKeepsIndependentPower() {
        let effect = PowerCredentialPolicy.onBadCredential(reuseJwCredentials: true)
        XCTAssertEqual(effect.domainToClear, .jw)
        XCTAssertTrue(effect.disableJwAutoLogin)
        XCTAssertTrue(effect.clearReuseJw)
        XCTAssertFalse(effect.clearPowerCredentialState)
    }

    func testIndependentPowerBadCredentialClearsOnlyPowerDomain() {
        let effect = PowerCredentialPolicy.onBadCredential(reuseJwCredentials: false)
        XCTAssertEqual(effect.domainToClear, .power)
        XCTAssertFalse(effect.disableJwAutoLogin)
        XCTAssertFalse(effect.clearReuseJw)
        XCTAssertTrue(effect.clearPowerCredentialState)
    }
}
