import Foundation
import Security
import CryptoKit

/// 对齐安卓 MainActivity 的 AndroidKeyStore + AES/GCM/NoPadding 加密存储
/// iOS: 密钥存 Keychain (kSecClassGenericPassword, 当 App 卸载才失效)，AES.GCM 加解密
class SecureStore {

    private let keyTag = "com.kos.zss.ios.key"
    private let svc   = "com.kos.zss.ios.store"

    // MARK: - Keychain 密钥
    private func getKey() -> SymmetricKey {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccount as String: keyTag,
            kSecAttrService as String: svc,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var item: CFTypeRef?
        let st = SecItemCopyMatching(query as CFDictionary, &item)
        if st == errSecSuccess, let data = item as? Data {
            return SymmetricKey(data: data)
        }
        // 生成新密钥并存 Keychain
        let newKey = SymmetricKey(size: .bits256)
        let d = newKey.withUnsafeBytes { Data($0) }
        let add: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccount as String: keyTag,
            kSecAttrService as String: svc,
            kSecValueData as String: d,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlock
        ]
        SecItemAdd(add as CFDictionary, nil)
        return newKey
    }

    // MARK: - AES.GCM 加解密
    private func seal(_ plain: String) -> String? {
        guard let data = plain.data(using: .utf8) else { return nil }
        do {
            let box = try AES.GCM.seal(data, using: getKey())
            guard let combined = box.combined else { return nil }
            return combined.base64EncodedString()
        } catch { return nil }
    }

    private func open(_ b64: String) -> String? {
        guard let d = Data(base64Encoded: b64),
              let box = try? AES.GCM.SealedBox(combined: d),
              let plain = try? AES.GCM.open(box, using: getKey()) else { return nil }
        return String(data: plain, encoding: .utf8)
    }

    // MARK: - 存储接口（UserDefaults 存密文，密钥在 Keychain）
    private func save(_ v: String, key: String) {
        if let enc = seal(v) { UserDefaults.standard.set(enc, forKey: key) }
    }
    private func load(_ key: String) -> String? {
        guard let enc = UserDefaults.standard.string(forKey: key) else { return nil }
        return open(enc)
    }

    func saveToken(_ t: String)      { save(t, key: "zss2_token_enc") }
    func loadToken() -> String?      { return load("zss2_token_enc") }

    func saveCreds(_ json: String)   { save(json, key: "zss2_creds_enc") }
    func loadCredsPlain() -> String? { return load("zss2_creds_enc") }

    func saveSnapshot(_ h: String)   { UserDefaults.standard.set(h, forKey: "zss2_snapshot") }
    func loadSnapshot() -> String?   { return UserDefaults.standard.string(forKey: "zss2_snapshot") }

    func clearAll() {
        UserDefaults.standard.removeObject(forKey: "zss2_token_enc")
        UserDefaults.standard.removeObject(forKey: "zss2_creds_enc")
    }
}
