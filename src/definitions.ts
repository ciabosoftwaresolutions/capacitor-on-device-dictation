import type { PermissionState, PluginListenerHandle } from '@capacitor/core';

export interface PermissionStatus {
  /** Microphone access. */
  microphone: PermissionState;
  /**
   * Speech recognition authorization (iOS/macOS). Always `granted` on
   * Android, where only the microphone permission is needed.
   */
  speechRecognition: PermissionState;
}

export interface LanguageOptions {
  /** BCP-47 language tag, e.g. `en-US` or `es-ES`. */
  language: string;
}

export interface AvailabilityResult {
  /**
   * `true` only if speech in this language can be recognised entirely on
   * the device. When it can't, the plugin reports `false` rather than
   * falling back to a cloud service.
   */
  available: boolean;
}

export interface StartOptions extends LanguageOptions {
  /** Emit `result` events while the user is still speaking. Default `true`. */
  partialResults?: boolean;
  /** Add punctuation automatically (iOS 16+ / macOS). Default `true`. */
  addsPunctuation?: boolean;
}

export interface DictationResult {
  /** Best transcription so far (or the final one). */
  text: string;
  /** `true` for the last result of a session. */
  isFinal: boolean;
}

export interface DictationEnd {
  /** Set when the session ended because of an error rather than normally. */
  error?: string;
}

/**
 * Speech-to-text that never leaves the device.
 *
 * - iOS / macOS (iPad apps on Apple silicon): `SFSpeechRecognizer` with
 *   `requiresOnDeviceRecognition`.
 * - Android 12+: `SpeechRecognizer.createOnDeviceSpeechRecognizer`.
 * - Web: not available (browser speech APIs typically stream audio to a
 *   server, which would defeat the purpose).
 */
export interface OnDeviceDictationPlugin {
  /** Whether on-device recognition is possible for `language` right now. */
  isAvailable(options: LanguageOptions): Promise<AvailabilityResult>;

  checkPermissions(): Promise<PermissionStatus>;

  /** Asks for microphone (and, on iOS, speech recognition) access. */
  requestPermissions(): Promise<PermissionStatus>;

  /**
   * Starts listening. Results arrive through the `result` listener and the
   * session finishes with `end` — after `stop()`, after a pause in speech
   * (Android), or on an error.
   */
  start(options: StartOptions): Promise<void>;

  /** Stops listening. The final `result` and `end` follow shortly. */
  stop(): Promise<void>;

  addListener(eventName: 'result', listenerFunc: (result: DictationResult) => void): Promise<PluginListenerHandle>;

  addListener(eventName: 'end', listenerFunc: (end: DictationEnd) => void): Promise<PluginListenerHandle>;

  /**
   * Android: the recogniser detected the end of speech (the final `result`
   * and `end` follow shortly). On iOS, sessions end when you call `stop()`.
   *
   * On Android 13+ the plugin records the microphone itself and streams the
   * audio to the recogniser, so the system's listening sounds don't play —
   * play your own start/stop tones if you want them. On Android 12 the
   * recogniser opens the microphone and may play its own sounds.
   */
  addListener(eventName: 'speechEnd', listenerFunc: () => void): Promise<PluginListenerHandle>;

  removeAllListeners(): Promise<void>;
}
