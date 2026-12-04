import { WebPlugin } from '@capacitor/core';

import type { AvailabilityResult, OnDeviceDictationPlugin, PermissionStatus } from './definitions';

/**
 * Browsers' speech recognition generally sends audio to a cloud service, so
 * the web implementation deliberately reports dictation as unavailable.
 */
export class OnDeviceDictationWeb extends WebPlugin implements OnDeviceDictationPlugin {
  async isAvailable(): Promise<AvailabilityResult> {
    return { available: false };
  }

  async checkPermissions(): Promise<PermissionStatus> {
    return { microphone: 'denied', speechRecognition: 'denied' };
  }

  async requestPermissions(): Promise<PermissionStatus> {
    return this.checkPermissions();
  }

  async start(): Promise<void> {
    throw this.unavailable('On-device dictation is not available on the web.');
  }

  async stop(): Promise<void> {
    /* nothing to stop */
  }
}
