package com.rs.net.decoders.handlers.impl;

import com.rs.engine.command.Commands;
import com.rs.game.model.entity.player.Player;
import com.rs.lib.net.packets.PacketHandler;
import com.rs.lib.net.packets.decoders.ClientCheat;

/** Copy of the stock handler, except a leading "::" typed in the developer console is ignored (as in the chat box). */
public class ClientCheatHandler implements PacketHandler<Player, ClientCheat> {

	@Override
	public void handle(Player player, ClientCheat packet) {
		if (!player.isRunning())
			return;
		try {
			String cmd = packet.getCommand();
			if (cmd != null) {
				cmd = cmd.trim();
				while (cmd.startsWith(":") || cmd.startsWith(";"))
					cmd = cmd.substring(1);
			}
			Commands.processCommand(player, cmd, true, packet.isClient());
		} catch(Throwable e) {

		}
	}

}
