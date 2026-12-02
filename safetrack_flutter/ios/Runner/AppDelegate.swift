import AudioToolbox
import Flutter
import MessageUI
import UIKit

@main
@objc class AppDelegate: FlutterAppDelegate, FlutterImplicitEngineDelegate {
  override func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
  ) -> Bool {
    return super.application(application, didFinishLaunchingWithOptions: launchOptions)
  }

  func didInitializeImplicitFlutterEngine(_ engineBridge: FlutterImplicitEngineBridge) {
    GeneratedPluginRegistrant.register(with: engineBridge.pluginRegistry)
    if let registrar = engineBridge.pluginRegistry.registrar(forPlugin: "SafeTrackNative") {
      SafeTrackNative.register(with: registrar)
    }
  }
}

/// Canal `safetrack/native` côté iOS. Apple interdit l'envoi automatique de SMS :
/// l'écran Messages s'ouvre pré-rempli avec tous les contacts, l'utilisateur touche « Envoyer ».
final class SafeTrackNative: NSObject, FlutterPlugin, MFMessageComposeViewControllerDelegate {
  private var pendingResult: FlutterResult?

  static func register(with registrar: FlutterPluginRegistrar) {
    let channel = FlutterMethodChannel(name: "safetrack/native", binaryMessenger: registrar.messenger())
    let instance = SafeTrackNative()
    registrar.addMethodCallDelegate(instance, channel: channel)
  }

  func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
    let args = call.arguments as? [String: Any]
    switch call.method {
    case "ready":
      result(["actions": [String](), "sms": [[String: Any]]()])
    case "composeSms":
      let recipients = args?["recipients"] as? [String] ?? []
      let body = args?["body"] as? String ?? ""
      composeSms(recipients: recipients, body: body, result: result)
    case "vibrate":
      AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
      result(nil)
    case "playTone":
      // Sons système courts ; muets quand le commutateur silencieux est activé.
      let tone = args?["tone"] as? String ?? ""
      let ids: [String: SystemSoundID] = [
        "tick": 1103, "tick_final": 1104, "alert": 1005, "cancel": 1053, "confirm": 1001,
      ]
      if let id = ids[tone] { AudioServicesPlaySystemSound(id) }
      result(nil)
    case "appVersion":
      let info = Bundle.main.infoDictionary
      let version = info?["CFBundleShortVersionString"] as? String ?? ""
      let build = info?["CFBundleVersion"] as? String ?? ""
      result("\(version) (\(build))")
    case "freeBytes":
      let attrs = try? FileManager.default.attributesOfFileSystem(forPath: NSHomeDirectory())
      result((attrs?[.systemFreeSize] as? NSNumber)?.int64Value)
    case "smsUnavailableReason":
      result(MFMessageComposeViewController.canSendText() ? nil : "Cet appareil ne peut pas envoyer de SMS.")
    case "isServiceRunning":
      result(false)
    case "sendSms":
      result(false)
    default:
      // Service de premier plan, notifications natives… : propres à Android.
      result(nil)
    }
  }

  private func topController() -> UIViewController? {
    let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
    let window = scenes.flatMap { $0.windows }.first { $0.isKeyWindow } ?? scenes.first?.windows.first
    var top = window?.rootViewController
    while let presented = top?.presentedViewController { top = presented }
    return top
  }

  private func composeSms(recipients: [String], body: String, result: @escaping FlutterResult) {
    guard MFMessageComposeViewController.canSendText(), let top = topController() else {
      result("unavailable")
      return
    }
    if pendingResult != nil {
      result("failed")
      return
    }
    let vc = MFMessageComposeViewController()
    vc.recipients = recipients
    vc.body = body
    vc.messageComposeDelegate = self
    pendingResult = result
    top.present(vc, animated: true)
  }

  func messageComposeViewController(_ controller: MFMessageComposeViewController, didFinishWith result: MessageComposeResult) {
    let value: String
    switch result {
    case .sent: value = "sent"
    case .cancelled: value = "cancelled"
    default: value = "failed"
    }
    controller.dismiss(animated: true)
    pendingResult?(value)
    pendingResult = nil
  }
}
