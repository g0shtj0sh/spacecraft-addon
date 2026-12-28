package fr.programmev1.mixin;
import com.spacecraft.script.CompiledScript;
import fr.programmev1.ProtectedRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
@Mixin(targets="com.spacecraft.logic.program.ProgrammableBlockEntity",remap=false)
public abstract class ProgramRuntimeMixin {
    @ModifyArg(method="runPending",at=@At(value="INVOKE",target="Lcom/spacecraft/script/Interpreter;run(Lcom/spacecraft/script/CompiledScript;Lcom/spacecraft/script/ScriptHost;Lcom/spacecraft/script/ScriptLimits;Ljava/lang/String;Ljava/util/Map;)Lcom/spacecraft/script/RunResult;",remap=false),index=0,require=0,remap=false)
    private CompiledScript programme_v1$market(CompiledScript original){
        return (CompiledScript)ProtectedRuntime.compiledFor(this,original);
    }
}
