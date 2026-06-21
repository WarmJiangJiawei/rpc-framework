package org.ginger.serialize;

import org.ginger.serialize.impl.KryoSerializer;
import org.junit.Assert;
import org.junit.Test;
import java.io.Serializable;

/**
 * Kryo 序列化器测试
 *
 * @author ginger
 */
public class KryoSerializerTest {

    public static class TestUser implements Serializable {
        private static final long serialVersionUID = 1L;
        private String name;
        private int age;

        public TestUser() {}

        public TestUser(String name, int age) {
            this.name = name;
            this.age = age;
        }

        public String getName() {
            return name;
        }

        public int getAge() {
            return age;
        }
    }

    @Test
    public void testKryo() {
        Serializer serializer = new KryoSerializer();
        TestUser user = new TestUser("Bob", 22);
        byte[] bytes = serializer.serialize(user);
        Assert.assertTrue(bytes.length > 0);

        TestUser deserialized = serializer.deserialize(bytes, TestUser.class);
        Assert.assertEquals("Bob", deserialized.getName());
        Assert.assertEquals(22, deserialized.getAge());
    }
}
