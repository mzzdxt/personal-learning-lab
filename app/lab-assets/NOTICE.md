# 实验资产来源

`efficientnet_lite0.tflite` 是 Google MediaPipe 发布的原始 EfficientNet-Lite0 浮点模型，`labels.txt` 提取自模型的内嵌标签。两者采用 Apache License 2.0。 [模型来源](https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite0/float32/1/efficientnet_lite0.tflite) · [许可全文](LICENSE-Apache-2.0.txt)

`flowers.tflite`、`flowers-int8.tflite` 和 `flowers-labels.txt` 来自本仓库的花卉分类训练与量化实验。训练使用 TensorFlow 的花卉数据集和 Keras MobileNetV2 的 ImageNet 预训练权重，相关命令及来源见 [实验 03](../../labs/03-train-three-classes/README.md) 和 [实验 06](../../labs/06-int8-quantization/README.md)。

三张花卉样图取自 TensorFlow 花卉数据集，经过方向校正、缩放和 PNG 转换，采用 [CC BY 2.0](https://creativecommons.org/licenses/by/2.0/)。作者出自数据集随附的 `LICENSE.txt`。 [数据集来源](https://www.tensorflow.org/tutorials/load_data/images#download_the_flowers_dataset)

| 文件 | 原作者 | 原图 |
| --- | --- | --- |
| `flowers-daisy.png` | Elliott Brown | [Flickr](https://www.flickr.com/photos/ell-r-brown/18684594849/) |
| `flowers-dandelion.png` | revolution540 | [Flickr](https://www.flickr.com/photos/128043305@N05/20754920332/) |
| `flowers-sunflowers.png` | Ron Cogswell | [Flickr](https://www.flickr.com/photos/22711505@N05/14925397351/) |

`face-demo.png` 和 `face-demo.mp4` 由实验脚本裁切、缩放并合成自 NASA 的 Eileen Collins 照片。scikit-image 将原图标为公有领域。 [原图说明](https://scikit-image.org/docs/stable/api/skimage.data.html#skimage.data.astronaut) · [准备脚本](../../labs/07-face-mosaic/prepare_fixtures.py)
