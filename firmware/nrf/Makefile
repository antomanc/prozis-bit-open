all: heartbeat.bin diagnostic.bin

%.bin: %.c app.ld
	arm-none-eabi-gcc -mcpu=cortex-m4 -mthumb -Os -ffreestanding -nostdlib -Wall -Wextra -Wl,--build-id=none -T app.ld -o $*.elf $<
	arm-none-eabi-objcopy -O binary $*.elf $@

CACHE ?= $(HOME)/.cache/bit-scale
SDK = $(CACHE)/sdk
ECC = $(CACHE)/ecc
SD = $(SDK)/components/softdevice/s112/headers
LIB = $(SDK)/components/libraries
FLAGS = -mcpu=cortex-m4 -mthumb -Os -ffreestanding -nostdlib -ffunction-sections -fdata-sections -Wall -Wextra -DNRF52810_XXAA -DS112 -DSOFTDEVICE_PRESENT -DNRF_SD_BLE_API_VERSION=6 -I$(SDK)/modules/nrfx/mdk -I$(SDK)/components/toolchain/cmsis/include -isystem $(SD) -isystem $(SD)/nrf52 -isystem $(CACHE)/usr/arm-none-eabi/include
LINK = -Wl,--build-id=none,--gc-sections -T runtime.ld
scale.bin: runtime.c bit.h runtime.ld scale.c measure.h
	arm-none-eabi-gcc $(FLAGS) -Wl,--defsym=BASE=0x1f000 $(LINK) runtime.c scale.c -lgcc -o scale.elf
	arm-none-eabi-size scale.elf
	arm-none-eabi-objcopy -O binary scale.elf $@

CRYPTO = -I. -I$(ECC) -I$(LIB)/sha256 -I$(LIB)/util -I$(SDK)/components -I$(SDK)/modules/nrfx -I$(SDK)/integration/nrfx -I$(SDK)/components/toolchain -DuECC_SUPPORTS_secp160r1=0 -DuECC_SUPPORTS_secp192r1=0 -DuECC_SUPPORTS_secp224r1=0 -DuECC_SUPPORTS_secp256k1=0 -DuECC_OPTIMIZATION_LEVEL=1 -DuECC_PLATFORM=0 -DuECC_WORD_SIZE=4
boot.bin: runtime.c bit.h runtime.ld boot.c owner.h sdk_config.h
	arm-none-eabi-gcc $(FLAGS) $(CRYPTO) -Wl,--defsym=BASE=0x19000 $(LINK) runtime.c boot.c $(LIB)/sha256/sha256.c $(ECC)/uECC.c -lgcc -o boot.elf
	arm-none-eabi-size boot.elf
	arm-none-eabi-objcopy -O binary boot.elf $@
