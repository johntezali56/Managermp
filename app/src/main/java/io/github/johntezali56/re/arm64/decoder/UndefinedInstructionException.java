package io.github.johntezali56.re.arm64.decoder;

public class UndefinedInstructionException extends IllegalArgumentException {
    public UndefinedInstructionException(String s) {
        super(s);
    }
}
