---
name: qupath-ci-denoise
description: Restore QuPath fluorescence images with Noise2Noise-FMD or FluoResFM.
---

# Denoise

OME-Zarr output carries available OME optical metadata for matched single-image inputs. A max-Z projection changes plane count. Use the actual output metadata to verify downstream calibration and channel values.

Use a `DENOISE` step before segmentation if objects are needed on the restored image. Its output is a new project image set. Noise2Noise-FMD is the default. FluoResFM uses CUDA and the installed weights and tokenizer. Use the native Denoise settings window to choose channels, strength, device and output. The workflow assigns the destination folder and processes whole images.

## Reference

https://cellular-imaging-amsterdam-umc.github.io/qupath-ci-catalog/extensions.html#denoise

- DENOISE (IMAGES → IMAGES) https://cellular-imaging-amsterdam-umc.github.io/qupath-ci-catalog/workflow.html#step-denoise
