---
name: qupath-ci-denoise
description: Restore QuPath fluorescence images with Noise2Noise-FMD or FluoResFM.
---

# Denoise

Use a `DENOISE` step before segmentation if objects are needed on the restored image. Its output is a new project image set. Noise2Noise-FMD is the default. FluoResFM uses CUDA and the installed weights and tokenizer. Use the native Denoise settings window to choose channels, strength, device and output. The workflow assigns the destination folder and processes whole images.
