package app.clipstudio.mobile;

import android.content.Context;
import android.opengl.GLES20;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.GlProgram;
import androidx.media3.common.util.GlUtil;
import androidx.media3.common.util.Size;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.BaseGlShaderProgram;
import androidx.media3.effect.GlEffect;
import androidx.media3.effect.GlShaderProgram;

/** Places the uncut video over a softly blurred crop of the same frame. */
@UnstableApi
final class BlurBackground implements GlEffect {
    @Override public GlShaderProgram toGlShaderProgram(Context context, boolean hdr) throws VideoFrameProcessingException {
        if (hdr) throw new VideoFrameProcessingException("HDR blur export is not supported");
        return new Shader();
    }
    private static final class Shader extends BaseGlShaderProgram {
        private GlProgram program;
        private float aspect;
        Shader() throws VideoFrameProcessingException {
            super(false, 1);
            try {
                program = new GlProgram("attribute vec4 aFramePosition; varying vec2 uv; void main(){gl_Position=aFramePosition;uv=aFramePosition.xy*0.5+0.5;}",
                    "precision mediump float; varying vec2 uv; uniform sampler2D tex; uniform float aspect; void main(){" +
                    "float target=0.5625; vec2 crop=uv; if(aspect>target) crop.x=(uv.x-0.5)*target/aspect+0.5; else crop.y=(uv.y-0.5)*aspect/target+0.5;" +
                    "vec4 bg=vec4(0.0); for(int x=-3;x<=3;x++){for(int y=-3;y<=3;y++){bg+=texture2D(tex,clamp(crop+vec2(float(x),float(y))*0.006,0.0,1.0));}} bg=bg/49.0*0.8;" +
                    "vec2 fg=uv; if(aspect>target) fg.y=(uv.y-0.5)*aspect/target+0.5; else fg.x=(uv.x-0.5)*target/aspect+0.5;" +
                    "if(fg.x>=0.0 && fg.x<=1.0 && fg.y>=0.0 && fg.y<=1.0) gl_FragColor=texture2D(tex,fg); else gl_FragColor=vec4(bg.rgb,1.0);}");
                program.setBufferAttribute("aFramePosition", new float[]{-1,-1, 1,-1, -1,1, 1,1}, 2);
            } catch (GlUtil.GlException e) { throw new VideoFrameProcessingException(e); }
        }
        @Override public Size configure(int width,int height) { aspect=(float)width/height;return new Size(1080,1920); }
        @Override public void drawFrame(int texture,long timeUs) throws VideoFrameProcessingException {
            try {program.use();program.setSamplerTexIdUniform("tex",texture,0);program.setFloatUniform("aspect",aspect);program.bindAttributesAndUniforms();GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);GlUtil.checkGlError();}
            catch (GlUtil.GlException e) {throw new VideoFrameProcessingException(e);}
        }
        @Override public void release() throws VideoFrameProcessingException {super.release();try{program.delete();}catch(GlUtil.GlException e){throw new VideoFrameProcessingException(e);}}
    }
}
