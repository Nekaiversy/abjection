package io.github.safedecimal.decayingaftermath.server;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises the same 26.4 argument validation that Fabric performs during world creation. No game is started. */
class CommandArgumentCompatibilityTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void medicalCommandTreePassesWorldCreationArgumentValidation() throws Exception {
        var method=MedicalCommands.class.getDeclaredMethod("buildRoot",String.class);
        method.setAccessible(true);
        @SuppressWarnings("unchecked")
        var builder=(com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack>)method.invoke(null,"abjection");
        var root=builder.build();
        assertTrue(validate(root)>0);
        var percent=(ArgumentCommandNode<?,?>)root.getChild("set").getChild("mood").getChild("percent");
        assertEquals(-100f,percent.getType().parse(new StringReader("-100")));
        assertEquals(100f,percent.getType().parse(new StringReader("100")));
        assertThrows(com.mojang.brigadier.exceptions.CommandSyntaxException.class,
                ()->percent.getType().parse(new StringReader("100.1")));
        var bool=(ArgumentCommandNode<?,?>)root.getChild("set").getChild("fracture").getChild("left_arm").getChild("state");
        assertEquals(true,bool.getType().parse(new StringReader("true")));
        assertEquals(false,bool.getType().parse(new StringReader("false")));
    }

    @Test void lifeCommandTreePassesWorldCreationValidationAndKeepsBounds() throws Exception {
        var root=ServerLifeSystem.buildCommand().build();
        assertTrue(validate(root)>0);
        var count=(ArgumentCommandNode<?,?>)root.getChild("set").getChild("count");
        assertEquals(0,count.getType().parse(new StringReader("0")));
        assertEquals(100,count.getType().parse(new StringReader("100")));
        assertThrows(com.mojang.brigadier.exceptions.CommandSyntaxException.class,
                ()->count.getType().parse(new StringReader("101")));
    }

    private static int validate(CommandNode<?> node) {
        int count=0;
        if(node instanceof ArgumentCommandNode<?,?> argument) {
            var serializable=assertDoesNotThrow(()->SerializableArgument.unwrapOrThrow(argument.getType()),node::getName);
            assertNotNull(serializable.type(),node::getName);
            count++;
        }
        for(var child:node.getChildren())count+=validate(child);
        return count;
    }
}
