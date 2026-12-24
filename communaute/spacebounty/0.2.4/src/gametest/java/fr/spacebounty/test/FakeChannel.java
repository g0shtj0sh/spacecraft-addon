package fr.spacebounty.test;

import io.netty.channel.ChannelHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

/** La connexion d'un faux joueur. Elle jette ce qu'elle reçoit : sinon tout s'entasse et la mémoire se remplit. */
final class FakeChannel extends EmbeddedChannel {
	FakeChannel(ChannelHandler handler) {
		super(handler);
	}

	@Override
	protected void handleOutboundMessage(Object message) {
		ReferenceCountUtil.release(message);
	}
}
