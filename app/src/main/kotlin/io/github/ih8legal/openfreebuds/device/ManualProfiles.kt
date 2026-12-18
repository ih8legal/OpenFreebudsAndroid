package io.github.ih8legal.openfreebuds.device

/**
 * Profiles ported by hand because `.github/scripts/gen_profiles.py` cannot translate the upstream driver
 * (it uses a handler or option the generator does not know yet). Normally empty.
 *
 * To add one: write the [DeviceProfile] here, map every Bluetooth name of the model in [byName], and add
 * the upstream driver class name to `.github/scripts/manual_profiles.txt` so the check knows it is covered.
 * A name listed here wins over the generated one.
 */
internal object ManualProfiles {
    val byName: Map<String, DeviceProfile> = emptyMap()
}
