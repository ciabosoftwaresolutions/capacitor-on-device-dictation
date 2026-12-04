import { OnDeviceDictation } from '@ciabosoftwaresolutions/capacitor-on-device-dictation';

const out = () => document.getElementById('transcript');
const status = (text) => (document.getElementById('status').textContent = text);

OnDeviceDictation.addListener('result', ({ text, isFinal }) => {
  out().textContent = text;
  if (isFinal) status('Final result');
});
OnDeviceDictation.addListener('end', ({ error }) => status(error ? `Ended: ${error}` : 'Ended'));

window.checkAvailable = async () => {
  const language = document.getElementById('language').value;
  const { available } = await OnDeviceDictation.isAvailable({ language });
  status(available ? `On-device dictation available for ${language}` : `Not available on-device for ${language}`);
};

window.startDictation = async () => {
  const perms = await OnDeviceDictation.requestPermissions();
  if (perms.microphone !== 'granted' || perms.speechRecognition !== 'granted') return status('Permission denied');
  const language = document.getElementById('language').value;
  out().textContent = '';
  status('Listening…');
  await OnDeviceDictation.start({ language }).catch((e) => status(e.message));
};

window.stopDictation = () => OnDeviceDictation.stop();
