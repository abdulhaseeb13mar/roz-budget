import {Config} from '@remotion/cli/config';

// The liquid shots are WebGL shaders: use the GPU through ANGLE.
Config.setChromiumOpenGlRenderer('angle-egl');
Config.setVideoImageFormat('jpeg');
Config.setJpegQuality(97);
Config.setOverwriteOutput(true);
Config.setEntryPoint('src/index.ts');
