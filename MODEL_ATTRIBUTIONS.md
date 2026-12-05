# AICreativeJ — model catalog and attributions

AICreativeJ downloads only one image model at a time. These models are optional downloads and are not bundled in the APK.

## Stable Diffusion 1.5 Q4_0
- File: `stable-diffusion-v1-5-pruned-emaonly-Q4_0.gguf`
- Source: https://huggingface.co/second-state/stable-diffusion-v1-5-GGUF
- Base model: RunwayML / CompVis Stable Diffusion v1.5
- License: CreativeML OpenRAIL-M. Consult the source repository and its license before redistribution or commercial use.
- Purpose: general-purpose image generation.

## DreamShaper 7 LCM Q4_0
- File: `dreamshaper-7-lcm-q4_0.gguf`
- Source: https://huggingface.co/darkmaniac7/TokForge-DreamShaper-LCM-GGUF-q4
- Base model: DreamShaper 7 by Lykon, with the Latent Consistency Model LoRA fused into the UNet.
- License: CreativeML OpenRAIL-M / OpenRAIL++-M inherited terms. The publisher also notes additional Lykon Civitai terms, including a no-selling condition for the model or merges. Respect the source terms; do not treat this file as unrestricted.
- Purpose: realistic-oriented style with LCM few-step sampling.
- Recommended sampler configuration from the model card: LCM sampler, LCM scheduler, 6 steps, CFG 1.5.
- Attribution: DreamShaper 7 by Lykon; LCM-LoRA SD1.5 by Latent Consistency; conversion tooling stable-diffusion.cpp by leejet.

## SD-Turbo Q4_0
- File: `sd_turbo_q4_0.gguf`
- Source: https://huggingface.co/samoudi/sd-turbo-gguf
- Base model: Stability AI SD-Turbo.
- License: Stability AI Community License. Consult the source model card and license for applicable use conditions.
- Purpose: distilled few-step generation prioritizing speed.
- Recommended sampler configuration from the model card: Euler ancestral, 4 steps, CFG 1.0.

## Runtime notes
- These are three different model choices, not just Q4/Q8 precision variants of the same checkpoint.
- Download sizes are approximate and may change if upstream files are replaced. SD-Turbo has a pinned expected size and SHA-256 check in the app. Other downloads are checked for a GGUF header and minimum plausible size.
- Successful compilation does not prove that each model loads or produces good results on every Android device. Device-level tests are required.
