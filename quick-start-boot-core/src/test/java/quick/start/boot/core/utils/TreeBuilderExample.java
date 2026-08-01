package quick.start.boot.core.utils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * TreeBuilder 使用示例
 */
public class TreeBuilderExample {

    /**
     * 示例节点类
     */
    public static class TreeNode {

        private Long id;

        private Long parentId;

        private String name;

        private List<TreeNode> children = new ArrayList<>();

        public TreeNode() {
        }

        public TreeNode(Long id, Long parentId, String name) {
            this.id = id;
            this.parentId = parentId;
            this.name = name;
        }

        // Getters and setters
        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getParentId() {
            return parentId;
        }

        public void setParentId(Long parentId) {
            this.parentId = parentId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public List<TreeNode> getChildren() {
            return children;
        }

        public void setChildren(List<TreeNode> children) {
            this.children = children;
        }

        @Override
        public String toString() {
            return "TreeNode{" + "id=" + id + ", parentId=" + parentId + ", name='" + name + '\'' + ", children="
                    + (children != null ? children.size() : 0) + " items" + '}';
        }

    }

    public static void main(String[] args) {
        // 创建测试数据
        List<TreeNode> nodes = createTestNodes();

        System.out.println("原始节点数据:");
        nodes.forEach(System.out::println);

        // 创建 TreeBuilder 实例
        TreeBuilder<TreeNode, Long> treeBuilder = TreeBuilder.createWithNaturalOrder(TreeNode::getId, // ID
                                                                                                      // 获取器
                TreeNode::getParentId, // 父ID获取器
                TreeNode::setChildren // 子节点设置器
        );

        try {
            // 构建完整树结构
            System.out.println("\n构建完整树结构:");
            List<TreeNode> tree = treeBuilder.buildTree(nodes);
            printTree(tree, 0);

            // 构建搜索结果树
            System.out.println("\n构建搜索结果树 (搜索ID为2和5的节点及其祖先):");
            Set<Long> searchIds = new HashSet<>(Arrays.asList(2L, 5L));
            List<TreeNode> searchTree = treeBuilder.buildSearchTree(nodes, searchIds);
            printTree(searchTree, 0);

        }
        catch (TreeBuilder.CyclicDependencyException e) {
            System.err.println("检测到循环依赖: " + e.getMessage());
        }
        catch (IllegalArgumentException e) {
            System.err.println("参数错误: " + e.getMessage());
        }
    }

    /**
     * 创建测试节点数据
     */
    private static List<TreeNode> createTestNodes() {
        List<TreeNode> nodes = new ArrayList<>();
        nodes.add(new TreeNode(1L, null, "根节点1"));
        nodes.add(new TreeNode(2L, 1L, "子节点1-1"));
        nodes.add(new TreeNode(3L, 1L, "子节点1-2"));
        nodes.add(new TreeNode(4L, 2L, "孙节点1-1-1"));
        nodes.add(new TreeNode(5L, 2L, "孙节点1-1-2"));
        nodes.add(new TreeNode(6L, null, "根节点2"));
        nodes.add(new TreeNode(7L, 6L, "子节点2-1"));
        return nodes;
    }

    /**
     * 打印树结构
     */
    private static void printTree(List<TreeNode> nodes, int depth) {
        StringBuilder indent = new StringBuilder();
        for (int i = 0; i < depth; i++) {
            indent.append("  ");
        }

        for (TreeNode node : nodes) {
            System.out.println(indent.toString() + "- " + node.getName() + " (ID: " + node.getId() + ")");
            if (node.getChildren() != null && !node.getChildren().isEmpty()) {
                printTree(node.getChildren(), depth + 1);
            }
        }
    }

}