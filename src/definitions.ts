export interface OnDeviceDictationPlugin {
  echo(options: { value: string }): Promise<{ value: string }>;
}
