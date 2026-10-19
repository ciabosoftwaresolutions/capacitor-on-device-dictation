import { registerPlugin } from '@capacitor/core';

import type { OnDeviceDictationPlugin } from './definitions';

const OnDeviceDictation = registerPlugin<OnDeviceDictationPlugin>('OnDeviceDictation', {
  web: () => import('./web').then((m) => new m.OnDeviceDictationWeb()),
});

export * from './definitions';
export { OnDeviceDictation };
