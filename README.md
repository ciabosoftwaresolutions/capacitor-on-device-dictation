# @ciabosoftwaresolutions/capacitor-on-device-dictation

Private speech-to-text for Capacitor: on-device only on iOS, macOS (iPad apps) and Android — audio never leaves the device.

## Why

Most speech-to-text options quietly send audio to a cloud service. This plugin only ever uses the device's own recogniser:

| Platform | Engine | Requirement |
| --- | --- | --- |
| iOS / iPadOS | `SFSpeechRecognizer` with `requiresOnDeviceRecognition = true` | iOS 15+, language supported on-device |
| macOS (iPhone/iPad app on Apple silicon) | same as iOS — experimental, not yet verified on a Mac | macOS 12+ |
| Android | `SpeechRecognizer.createOnDeviceSpeechRecognizer` | Android 12+ with an on-device recognition service |
| Web | not available (browser speech APIs use the cloud) | — |

If on-device recognition isn't possible, `isAvailable()` returns `false` — it never falls back to a server.

## Setup

**iOS** — add to `Info.plist`:

- `NSMicrophoneUsageDescription`
- `NSSpeechRecognitionUsageDescription`

**Android** — `RECORD_AUDIO` is added by the plugin's manifest.

## Usage

```ts
import { OnDeviceDictation } from '@ciabosoftwaresolutions/capacitor-on-device-dictation';

const { available } = await OnDeviceDictation.isAvailable({ language: 'en-US' });
if (available) {
  await OnDeviceDictation.requestPermissions();
  await OnDeviceDictation.addListener('result', ({ text, isFinal }) => console.log(text, isFinal));
  await OnDeviceDictation.addListener('end', ({ error }) => console.log('done', error));
  await OnDeviceDictation.start({ language: 'en-US' });
  // …later
  await OnDeviceDictation.stop();
}
```

On iOS the session keeps listening until `stop()` is called (stop it after a pause yourself if you want);
Android ends the session on its own after a pause in speech.

Calling `start()` while a session is running replaces it: the old session ends without an `end` event.

## License

MIT

## Install

To use npm

```bash
npm install @ciabosoftwaresolutions/capacitor-on-device-dictation
```

To use yarn

```bash
yarn add @ciabosoftwaresolutions/capacitor-on-device-dictation
```

Sync native files

```bash
npx cap sync
```

## API

<docgen-index>

* [`isAvailable(...)`](#isavailable)
* [`checkPermissions()`](#checkpermissions)
* [`requestPermissions()`](#requestpermissions)
* [`start(...)`](#start)
* [`stop()`](#stop)
* [`addListener('result', ...)`](#addlistenerresult-)
* [`addListener('end', ...)`](#addlistenerend-)
* [`addListener('speechEnd', ...)`](#addlistenerspeechend-)
* [`removeAllListeners()`](#removealllisteners)
* [Interfaces](#interfaces)
* [Type Aliases](#type-aliases)

</docgen-index>

<docgen-api>
<!--Update the source file JSDoc comments and rerun docgen to update the docs below-->

Speech-to-text that never leaves the device.

- iOS / macOS (iPad apps on Apple silicon): `SFSpeechRecognizer` with
  `requiresOnDeviceRecognition`.
- Android 12+: `SpeechRecognizer.createOnDeviceSpeechRecognizer`.
- Web: not available (browser speech APIs typically stream audio to a
  server, which would defeat the purpose).

### isAvailable(...)

```typescript
isAvailable(options: LanguageOptions) => Promise<AvailabilityResult>
```

Whether on-device recognition is possible for `language` right now.

| Param         | Type                                                        |
| ------------- | ----------------------------------------------------------- |
| **`options`** | <code><a href="#languageoptions">LanguageOptions</a></code> |

**Returns:** <code>Promise&lt;<a href="#availabilityresult">AvailabilityResult</a>&gt;</code>

--------------------


### checkPermissions()

```typescript
checkPermissions() => Promise<PermissionStatus>
```

**Returns:** <code>Promise&lt;<a href="#permissionstatus">PermissionStatus</a>&gt;</code>

--------------------


### requestPermissions()

```typescript
requestPermissions() => Promise<PermissionStatus>
```

Asks for microphone (and, on iOS, speech recognition) access.

**Returns:** <code>Promise&lt;<a href="#permissionstatus">PermissionStatus</a>&gt;</code>

--------------------


### start(...)

```typescript
start(options: StartOptions) => Promise<void>
```

Starts listening. Results arrive through the `result` listener and the
session finishes with `end` — after `stop()`, after a pause in speech
(Android), or on an error.

| Param         | Type                                                  |
| ------------- | ----------------------------------------------------- |
| **`options`** | <code><a href="#startoptions">StartOptions</a></code> |

--------------------


### stop()

```typescript
stop() => Promise<void>
```

Stops listening. The final `result` and `end` follow shortly.

--------------------


### addListener('result', ...)

```typescript
addListener(eventName: 'result', listenerFunc: (result: DictationResult) => void) => Promise<PluginListenerHandle>
```

| Param              | Type                                                                             |
| ------------------ | -------------------------------------------------------------------------------- |
| **`eventName`**    | <code>'result'</code>                                                            |
| **`listenerFunc`** | <code>(result: <a href="#dictationresult">DictationResult</a>) =&gt; void</code> |

**Returns:** <code>Promise&lt;<a href="#pluginlistenerhandle">PluginListenerHandle</a>&gt;</code>

--------------------


### addListener('end', ...)

```typescript
addListener(eventName: 'end', listenerFunc: (end: DictationEnd) => void) => Promise<PluginListenerHandle>
```

| Param              | Type                                                                    |
| ------------------ | ----------------------------------------------------------------------- |
| **`eventName`**    | <code>'end'</code>                                                      |
| **`listenerFunc`** | <code>(end: <a href="#dictationend">DictationEnd</a>) =&gt; void</code> |

**Returns:** <code>Promise&lt;<a href="#pluginlistenerhandle">PluginListenerHandle</a>&gt;</code>

--------------------


### addListener('speechEnd', ...)

```typescript
addListener(eventName: 'speechEnd', listenerFunc: () => void) => Promise<PluginListenerHandle>
```

Android: the recogniser detected the end of speech (the final `result`
and `end` follow shortly). On iOS, sessions end when you call `stop()`.

On Android 13+ the plugin records the microphone itself and streams the
audio to the recogniser, so the system's listening sounds don't play —
play your own start/stop tones if you want them. On Android 12 the
recogniser opens the microphone and may play its own sounds.

| Param              | Type                       |
| ------------------ | -------------------------- |
| **`eventName`**    | <code>'speechEnd'</code>   |
| **`listenerFunc`** | <code>() =&gt; void</code> |

**Returns:** <code>Promise&lt;<a href="#pluginlistenerhandle">PluginListenerHandle</a>&gt;</code>

--------------------


### removeAllListeners()

```typescript
removeAllListeners() => Promise<void>
```

--------------------


### Interfaces


#### AvailabilityResult

| Prop            | Type                 | Description                                                                                                                                                             |
| --------------- | -------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **`available`** | <code>boolean</code> | `true` only if speech in this language can be recognised entirely on the device. When it can't, the plugin reports `false` rather than falling back to a cloud service. |


#### LanguageOptions

| Prop           | Type                | Description                                   |
| -------------- | ------------------- | --------------------------------------------- |
| **`language`** | <code>string</code> | BCP-47 language tag, e.g. `en-US` or `es-ES`. |


#### PermissionStatus

| Prop                    | Type                                                        | Description                                                                                                                |
| ----------------------- | ----------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------- |
| **`microphone`**        | <code><a href="#permissionstate">PermissionState</a></code> | Microphone access.                                                                                                         |
| **`speechRecognition`** | <code><a href="#permissionstate">PermissionState</a></code> | Speech recognition authorization (iOS/macOS). Always `granted` on Android, where only the microphone permission is needed. |


#### StartOptions

| Prop                  | Type                 | Description                                                            |
| --------------------- | -------------------- | ---------------------------------------------------------------------- |
| **`partialResults`**  | <code>boolean</code> | Emit `result` events while the user is still speaking. Default `true`. |
| **`addsPunctuation`** | <code>boolean</code> | Add punctuation automatically (iOS 16+ / macOS). Default `true`.       |


#### PluginListenerHandle

| Prop         | Type                                      |
| ------------ | ----------------------------------------- |
| **`remove`** | <code>() =&gt; Promise&lt;void&gt;</code> |


#### DictationResult

| Prop          | Type                 | Description                                   |
| ------------- | -------------------- | --------------------------------------------- |
| **`text`**    | <code>string</code>  | Best transcription so far (or the final one). |
| **`isFinal`** | <code>boolean</code> | `true` for the last result of a session.      |


#### DictationEnd

| Prop        | Type                | Description                                                          |
| ----------- | ------------------- | -------------------------------------------------------------------- |
| **`error`** | <code>string</code> | Set when the session ended because of an error rather than normally. |


### Type Aliases


#### PermissionState

<code>'prompt' | 'prompt-with-rationale' | 'granted' | 'denied'</code>

</docgen-api>
