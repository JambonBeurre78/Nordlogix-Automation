# Nordlogix Automation 1.0.1

Bug fix release. Saves, projects and drives of 1.0.0 load unchanged.

## Fixes

- **Drives with an MDG motor no longer stop and restart on a slow-down.** A drive slowing a Mekanism Diesel Generators motor to a lower (non zero) speed used to start the motor's stop ramp, so the motor ran down to 0 and restarted while the drive reported the new speed. Now only a stop or a reversal brakes the motor; a slow-down follows the motor's own ramp.
- **Weak supply no longer flips the target speed.** A drive whose FE buffer ran dry now restarts at 640 FE (1 s at full speed) instead of switching on and off every other tick, so the setpoint no longer jumps between 0 and the commanded speed on a supply weaker than the drive's draw.
- **Version number.** The jar now carries its version in the manifest, so the mod shows as 1.0.1 (not as an unknown version) in the mod list.
- **Third-party notice.** The jar now ships `THIRD_PARTY_NOTICES.md` (Mekanism, MIT) for the textures made with the Mekanism style pipeline.

See `docs/DRIVES.md` for the drive behaviour.
