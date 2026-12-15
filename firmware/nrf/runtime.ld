ENTRY(start)
MEMORY {
 FLASH(rx) : ORIGIN = BASE, LENGTH = 24K - 128
 RAM(rwx) : ORIGIN = 0x20003000, LENGTH = 12K - 64
}
SECTIONS {
 .text : { KEEP(*(.vectors)) *(.text*) *(.rodata*) . = ALIGN(4); } >FLASH
 .data : { _data = .; *(.data*) . = ALIGN(4); _edata = .; } >RAM AT>FLASH
 _load = LOADADDR(.data);
 .bss (NOLOAD) : { _zero = .; *(.bss*) *(COMMON) . = ALIGN(4); _end = .; } >RAM
 ASSERT(_end <= 0x20004FC0, "Less than 4 KiB stack")
}
