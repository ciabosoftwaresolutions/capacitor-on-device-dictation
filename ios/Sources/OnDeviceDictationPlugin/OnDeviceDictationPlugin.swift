import AVFoundation
import Capacitor
import Foundation
import Speech

/// Speech-to-text that never leaves the device: `SFSpeechRecognizer` with
/// on-device recognition *required*. If a language can't be recognised
/// locally, `isAvailable` reports `false` instead of falling back to Apple's
/// servers.
@objc(OnDeviceDictationPlugin)
public class OnDeviceDictationPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "OnDeviceDictationPlugin"
    public let jsName = "OnDeviceDictation"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "isAvailable", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "checkPermissions", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "requestPermissions", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "start", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "stop", returnType: CAPPluginReturnPromise)
    ]

    private let engine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    /// Guards against a second `end` when cancelling fires the task's error
    /// callback after the session has already been wrapped up.
    private var active = false

    private func recognizer(for language: String?) -> SFSpeechRecognizer? {
        guard let recognizer = SFSpeechRecognizer(locale: Locale(identifier: language ?? "en-US")),
              recognizer.supportsOnDeviceRecognition else { return nil }
        return recognizer
    }

    @objc func isAvailable(_ call: CAPPluginCall) {
        call.resolve(["available": recognizer(for: call.getString("language")) != nil])
    }

    // MARK: Permissions

    @objc override public func checkPermissions(_ call: CAPPluginCall) {
        call.resolve(permissionStatus())
    }

    @objc override public func requestPermissions(_ call: CAPPluginCall) {
        SFSpeechRecognizer.requestAuthorization { _ in
            Self.requestMicrophone { _ in
                call.resolve(self.permissionStatus())
            }
        }
    }

    private func permissionStatus() -> [String: String] {
        let speech: String
        switch SFSpeechRecognizer.authorizationStatus() {
        case .authorized: speech = "granted"
        case .denied, .restricted: speech = "denied"
        default: speech = "prompt"
        }
        let mic: String
        if #available(iOS 17.0, *) {
            switch AVAudioApplication.shared.recordPermission {
            case .granted: mic = "granted"
            case .denied: mic = "denied"
            default: mic = "prompt"
            }
        } else {
            switch AVAudioSession.sharedInstance().recordPermission {
            case .granted: mic = "granted"
            case .denied: mic = "denied"
            default: mic = "prompt"
            }
        }
        return ["microphone": mic, "speechRecognition": speech]
    }

    private static func requestMicrophone(_ done: @escaping (Bool) -> Void) {
        if #available(iOS 17.0, *) {
            AVAudioApplication.requestRecordPermission(completionHandler: done)
        } else {
            AVAudioSession.sharedInstance().requestRecordPermission(done)
        }
    }

    // MARK: Listening

    @objc func start(_ call: CAPPluginCall) {
        DispatchQueue.main.async {
            self.finish(error: nil, notify: false)
            guard let recognizer = self.recognizer(for: call.getString("language")), recognizer.isAvailable else {
                call.reject("On-device recognition is not available for this language.", "UNAVAILABLE")
                return
            }
            let status = self.permissionStatus()
            guard status["microphone"] == "granted", status["speechRecognition"] == "granted" else {
                call.reject("Microphone and speech recognition permission are required.", "PERMISSION_DENIED")
                return
            }
            do {
                let session = AVAudioSession.sharedInstance()
                try session.setCategory(.playAndRecord, mode: .measurement, options: [.duckOthers, .defaultToSpeaker])
                try session.setActive(true, options: .notifyOthersOnDeactivation)

                let request = SFSpeechAudioBufferRecognitionRequest()
                request.requiresOnDeviceRecognition = true
                request.shouldReportPartialResults = call.getBool("partialResults") ?? true
                if #available(iOS 16.0, *) {
                    request.addsPunctuation = call.getBool("addsPunctuation") ?? true
                }
                self.request = request

                // Tap with the microphone's own hardware format. A mismatched
                // format (e.g. after the session changes the sample rate, as
                // happens on Macs) or a 0 Hz one (no usable input) makes
                // installTap raise an Objective-C exception, which crashes
                // the app — so check it first and reject instead.
                let input = self.engine.inputNode
                let format = input.inputFormat(forBus: 0)
                guard format.sampleRate > 0, format.channelCount > 0 else {
                    self.finish(error: nil, notify: false)
                    call.reject("No microphone input is available.", "NO_INPUT")
                    return
                }
                input.removeTap(onBus: 0)
                input.installTap(onBus: 0, bufferSize: 1024, format: format) { buffer, _ in
                    request.append(buffer)
                }
                self.engine.prepare()
                try self.engine.start()
                self.active = true

                self.task = recognizer.recognitionTask(with: request) { [weak self] result, error in
                    DispatchQueue.main.async {
                        guard let self, self.active else { return }
                        if let result {
                            self.notifyListeners("result", data: [
                                "text": result.bestTranscription.formattedString,
                                "isFinal": result.isFinal
                            ])
                        }
                        if result?.isFinal == true {
                            self.finish(error: nil, notify: true)
                        } else if let error {
                            self.finish(error: error.localizedDescription, notify: true)
                        }
                    }
                }
                call.resolve()
            } catch {
                self.finish(error: nil, notify: false)
                call.reject(error.localizedDescription, "START_FAILED")
            }
        }
    }

    @objc func stop(_ call: CAPPluginCall) {
        DispatchQueue.main.async {
            if self.engine.isRunning {
                self.engine.stop()
                self.engine.inputNode.removeTap(onBus: 0)
            }
            // The recogniser delivers its final result, then the task ends.
            self.request?.endAudio()
            call.resolve()
        }
    }

    private func finish(error: String?, notify: Bool) {
        let wasActive = active
        active = false
        if engine.isRunning { engine.stop() }
        engine.inputNode.removeTap(onBus: 0)
        request?.endAudio()
        task?.cancel()
        request = nil
        task = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        if notify && wasActive {
            notifyListeners("end", data: error.map { ["error": $0] } ?? [:])
        }
    }
}
