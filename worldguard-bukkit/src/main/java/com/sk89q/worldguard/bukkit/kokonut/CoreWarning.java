/*
 * WorldGuard, a suite of tools for Minecraft
 * Copyright (C) sk89q <http://www.sk89q.com>
 * Copyright (C) WorldGuard team and contributors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License
 * for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package com.sk89q.worldguard.bukkit.kokonut;

import kr.gomsv.kokonutCore.api.util.MessageUtil;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

/**
 * 에고버스: refusals and region warnings as Kokonut-Core's personal warning (Kokonut_HUD, above the hotbar).
 * Only call after confirming Kokonut-Core is enabled.
 */
public final class CoreWarning {

    /** The default deny messages start with this; the warning panel already has its icon. */
    private static final String HEADING = "안내:";

    private CoreWarning() {
    }

    /** @param message may have § colour codes; the panel has its own colours */
    public static void send(Player player, String message) {
        MessageUtil.sendWarning(player, LegacyComponentSerializer.legacySection().deserialize(strip(message)));
    }

    static String strip(String message) {
        String plain = message.replaceAll("(?i)§[0-9a-fk-orx]", "").replace("\\n", "\n").strip();
        return plain.startsWith(HEADING) ? plain.substring(HEADING.length()).strip() : plain;
    }
}
