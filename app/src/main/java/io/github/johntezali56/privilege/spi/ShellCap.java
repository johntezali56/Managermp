/*
 * Privilege layer — service provider interface.
 */
package io.github.johntezali56.privilege.spi;

import io.github.johntezali56.privilege.api.ShellSession;

/** Backend can execute shell commands. */
public interface ShellCap extends Capability {
    ShellSession openShell();
}
