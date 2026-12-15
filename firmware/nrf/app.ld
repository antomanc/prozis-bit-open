SECTIONS {
  .text 0x19000 : { KEEP(*(.vectors)) *(.text*) *(.rodata*) }
}
