/*
 * Privilege layer — service provider interface.
 */
package io.github.johntezali56.privilege.spi;

import io.github.johntezali56.privilege.api.InstallerSession;
import android.content.Context;

/** Backend can silently install packages. */
public interface InstallerCap extends Capability {
    InstallerSession openInstaller(Context context);
}
