#include <unistd.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/*
 * aapt2 是 Google 只发布 x86_64 的二进制，本机是 arm64。
 * 这里提供一个真正的 ELF 可执行文件，转交给 qemu-x86_64 执行真正的 aapt2。
 */
int main(int argc, char **argv) {
    const char *qemu = "/usr/bin/qemu-x86_64-static";
    const char *real = "/usr/local/lib/aapt2/aapt2";

    char **args = calloc((size_t)argc + 2, sizeof(char *));
    if (!args) return 127;

    args[0] = (char *)qemu;
    args[1] = (char *)real;
    for (int i = 1; i < argc; i++) {
        args[i + 1] = argv[i];
    }
    args[argc + 1] = NULL;

    execv(qemu, args);
    perror("execv qemu");
    return 127;
}
