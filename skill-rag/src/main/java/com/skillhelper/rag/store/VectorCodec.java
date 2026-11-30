package com.skillhelper.rag.store;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName VectorCodec.java
 */

/**
 * 向量与字节串之间的编解码 + 余弦相似度计算。
 *
 * 为什么用 float32 小端序裸二进制，不用 JSON / 逗号分隔字符串：
 *   1024 维写成 JSON 文本约 12KB，二进制只要 4KB；更要紧的是读出来还要再解析一遍字符串，
 *   500 条切片启动装载会从几十毫秒涨到几百毫秒。二进制可以直接
 *   ByteBuffer → FloatBuffer 零拷贝转成 float[]。
 *
 * 为什么固定小端序：
 *   x86 / ARM 都是小端，实际上大端机器几乎不会遇到；但显式声明字节序能保证
 *   「同一个库文件换台机器读出来还是同一组数」，不依赖 JVM 的 nativeOrder。
 *   将来用别的语言（Python 脚本导数据、Go 服务读）也只需按 LE 解析。
 *
 * 为什么不用 Embedding.normalize() 存归一化后的向量：
 *   bge / text-embedding 系列模型的输出未归一化，但归一化本身要改坏原始数据。
 *   保留原始向量 + 缓存 L2 模长，检索时算 dot/(|a||b|)，语义等价且不丢精度，
 *   将来要改用内积或欧氏距离也不用重算向量。
 */
public final class VectorCodec {

    private VectorCodec() {
    }

    /** float[] → 小端序 float32 字节串 */
    public static byte[] toBytes(float[] vector) {
        if (vector == null) {
            return null;
        }
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer
                .allocate(vector.length * Float.BYTES)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        buffer.asFloatBuffer().put(vector);
        return buffer.array();
    }

    /** 小端序 float32 字节串 → float[] */
    public static float[] toFloats(byte[] bytes) {
        if (bytes == null || bytes.length < Float.BYTES) {
            return null;
        }
        java.nio.FloatBuffer floatBuffer = java.nio.ByteBuffer
                .wrap(bytes)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .asFloatBuffer();
        float[] vector = new float[floatBuffer.remaining()];
        floatBuffer.get(vector);
        return vector;
    }

    /** L2 模长 */
    public static double norm(float[] vector) {
        if (vector == null || vector.length == 0) {
            return 0D;
        }
        double sum = 0D;
        for (float value : vector) {
            sum += (double) value * value;
        }
        return Math.sqrt(sum);
    }

    /**
     * 余弦相似度，取值范围 [-1, 1]。
     *
     * 传入已算好的模长是为了避免在暴力检索里对同一个库向量反复求模：
     * 库向量的模长在入库时就存进 norm 列了，这里直接用。
     * 任一向量模长为 0 时返回 0（零向量没有方向，谈不上相似）。
     */
    public static double cosine(float[] a, double normA, float[] b, double normB) {
        if (a == null || b == null || a.length != b.length) {
            // 维度不一致直接判不相似，而不是抛异常：
            // 换过向量模型但没重建知识库时，旧切片维度不同是最常见的情况，
            // 让它安静地不参与排序，比整条提问 500 报错好得多（状态接口会提示需重建）。
            return 0D;
        }
        if (normA <= 0D || normB <= 0D) {
            return 0D;
        }
        double dot = 0D;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
        }
        return dot / (normA * normB);
    }
}
