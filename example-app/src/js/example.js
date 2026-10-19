import { OnDeviceDictation } from '@ciabosoftwaresolutions/capacitor-on-device-dictation';

window.testEcho = () => {
    const inputValue = document.getElementById("echoInput").value;
    OnDeviceDictation.echo({ value: inputValue })
}
