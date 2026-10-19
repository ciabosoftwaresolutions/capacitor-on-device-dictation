import { WebPlugin } from '@capacitor/core';

import type { OnDeviceDictationPlugin } from './definitions';

export class OnDeviceDictationWeb extends WebPlugin implements OnDeviceDictationPlugin {
  async echo(options: { value: string }): Promise<{ value: string }> {
    console.log('ECHO', options);
    return options;
  }
}
