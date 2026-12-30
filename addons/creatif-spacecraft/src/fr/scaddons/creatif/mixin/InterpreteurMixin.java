package fr.scaddons.creatif.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.script.Ast;
import com.spacecraft.script.Interpreter;
import com.spacecraft.script.ScriptValue;
import fr.scaddons.creatif.depanneur.programme.Suivi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Regarde passer un programme pendant un essai du Dépanneur ; ne change jamais une instruction ni une valeur.
 * Hors essai : une lecture de champ, sans objet créé. Facultatif : si SpaceCraft change, le Dépanneur dit que le pas à pas manque.
 */
@Mixin(Interpreter.class)
abstract class InterpreteurMixin {
	@ModifyVariable(method = "exec", at = @At("HEAD"), argsOnly = true, require = 0)
	private Ast.Stmt sc_creatif$instruction(Ast.Stmt instruction) {
		Suivi suivi = Suivi.courant();
		if (suivi != null) suivi.instruction(instruction);
		return instruction;
	}

	@ModifyReturnValue(method = "eval", at = @At("RETURN"), require = 0)
	private ScriptValue sc_creatif$valeur(ScriptValue valeur, @Local(argsOnly = true) Ast.Expr expression) {
		Suivi suivi = Suivi.courant();
		if (suivi != null) suivi.valeur(expression, valeur);
		return valeur;
	}
}
