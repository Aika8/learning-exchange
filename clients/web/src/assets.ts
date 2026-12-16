// The minor-unit scale of each asset, in one place for the whole web client: how many decimal places
// formatMinor/parseToMinor use. The same table as the mobile client's (parity-assets.test.ts checks it).

/** Decimal places of each asset's minor unit; unknown assets show as whole units. */
export const ASSET_SCALE: Readonly<Record<string, number>> = { SPARK: 2, SILK: 0, AMBER: 0 };

export function assetScale(asset: string): number {
  return ASSET_SCALE[asset] ?? 0;
}

/** SPARK is the quote currency: statement, fund, bond, company and review money are in its minor units. */
export const SPARK_SCALE = assetScale('SPARK');
