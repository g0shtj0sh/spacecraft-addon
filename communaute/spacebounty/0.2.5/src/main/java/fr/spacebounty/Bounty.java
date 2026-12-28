package fr.spacebounty;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/** Une prime. since = début de l'état actuel. */
public record Bounty(UUID id, Who target, Who poster, long reward, long tax, long created, long since, State state, Optional<Who> hunter) {
	public enum State { OPEN, HUNTED, KILLED }

	public record Who(UUID id, String name) {
		static final Codec<Who> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Who::id), Codec.STRING.fieldOf("name").forGetter(Who::name)).apply(i, Who::new));
	}

	static final Codec<Bounty> CODEC = RecordCodecBuilder.create(i -> i.group(
		UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Bounty::id),
		Who.CODEC.fieldOf("target").forGetter(Bounty::target),
		Who.CODEC.fieldOf("poster").forGetter(Bounty::poster),
		Codec.LONG.fieldOf("reward").forGetter(Bounty::reward),
		Codec.LONG.fieldOf("tax").forGetter(Bounty::tax),
		Codec.LONG.fieldOf("created").forGetter(Bounty::created),
		Codec.LONG.fieldOf("since").forGetter(Bounty::since),
		Codec.STRING.xmap(State::valueOf, State::name).fieldOf("state").forGetter(Bounty::state),
		Who.CODEC.optionalFieldOf("hunter").forGetter(Bounty::hunter)).apply(i, Bounty::new));

	Bounty to(State next, Optional<Who> who) {
		return new Bounty(id, target, poster, reward, tax, created, System.currentTimeMillis(), next, who);
	}

	boolean huntedBy(UUID player) {
		return state == State.HUNTED && hunter.isPresent() && hunter.get().id().equals(player);
	}
}
