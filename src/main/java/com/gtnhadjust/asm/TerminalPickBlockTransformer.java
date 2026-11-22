package com.gtnhadjust.asm;

import net.minecraft.launchwrapper.IClassTransformer;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Filter the incompatible GTNR mixin before UniMixins registers the returned list. */
public final class TerminalPickBlockTransformer implements IClassTransformer {

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (!"com.xyp.gtneverreset.mixins.LateMixinsLoader".equals(transformedName)) return bytes;
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {

            @Override
            public MethodVisitor visitMethod(int access, String method, String descriptor, String signature,
                String[] exceptions) {
                MethodVisitor visitor = super.visitMethod(access, method, descriptor, signature, exceptions);
                if (!"getMixins".equals(method) || !"(Ljava/util/Set;)Ljava/util/List;".equals(descriptor))
                    return visitor;
                return new MethodVisitor(Opcodes.ASM5, visitor) {

                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.ARETURN) super.visitMethodInsn(
                            Opcodes.INVOKESTATIC,
                            "com/gtnhadjust/TerminalPickBlockCompat",
                            "filterGtnrMixins",
                            "(Ljava/util/List;)Ljava/util/List;",
                            false);
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
